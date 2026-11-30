package com.cre.config.server.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.util.StringUtils;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(
            PasswordEncoder passwordEncoder,
            @Value("${CONFIG_SERVER_USERNAME}") String username,
            @Value("${CONFIG_SERVER_PASSWORD}") String password,
            @Value("${CONFIG_SERVER_MAIN_USERNAME}") String mainUsername,
            @Value("${CONFIG_SERVER_MAIN_PASSWORD}") String mainPassword) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)
                || !StringUtils.hasText(mainUsername) || !StringUtils.hasText(mainPassword)) {
            throw new IllegalArgumentException("Config Server dev and main credentials must not be empty");
        }
        if (username.equalsIgnoreCase(mainUsername) || password.equals(mainPassword)) {
            throw new IllegalArgumentException("Config Server dev and main credentials must be different");
        }
        UserDetails devUser = User.builder()
                .username(username)
                .password(passwordEncoder.encode(password))
                .roles("CONFIG_DEV")
                .build();
        UserDetails mainUser = User.builder()
                .username(mainUsername)
                .password(passwordEncoder.encode(mainPassword))
                .roles("CONFIG_MAIN")
                .build();

        return new InMemoryUserDetailsManager(devUser, mainUser);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${spring.cloud.config.server.git.default-label}") String defaultLabel) throws Exception {
        if (!"main".equals(defaultLabel) && !"dev".equals(defaultLabel)) {
            throw new IllegalArgumentException("The default Git label must be main or dev");
        }
        String path = "^/[A-Za-z0-9_-]+/[A-Za-z0-9_,\\-]+";
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(RegexRequestMatcher.regexMatcher(path + "/main$")).hasRole("CONFIG_MAIN")
                        .requestMatchers(RegexRequestMatcher.regexMatcher(path + "/dev$")).hasRole("CONFIG_DEV")
                        .requestMatchers(RegexRequestMatcher.regexMatcher(path + "$"))
                            .hasRole("CONFIG_" + defaultLabel.toUpperCase(java.util.Locale.ROOT))
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }
}