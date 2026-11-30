package com.cre.config.server;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.profiles.active=native",
        "spring.cloud.config.server.native.search-locations=classpath:/test-config",
        "spring.cloud.config.server.git.default-label=dev",
        "CONFIG_SERVER_USERNAME=test-client",
        "CONFIG_SERVER_PASSWORD=test-password",
        "CONFIG_SERVER_MAIN_USERNAME=main-client",
        "CONFIG_SERVER_MAIN_PASSWORD=main-password"
})
class DevDefaultTests {
    @LocalServerPort
    private int port;

    @Test
    void defaultLabelUsesDevCredentials() throws Exception {
        assertEquals(200, status("test-client:test-password"));
        assertEquals(403, status("main-client:main-password"));
    }

    private int status(String credentials) throws Exception {
        String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/worker-02/dev"))
                .header("Authorization", "Basic " + encoded)
                .GET()
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
