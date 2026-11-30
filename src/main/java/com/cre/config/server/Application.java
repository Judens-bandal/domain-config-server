package com.cre.config.server;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

import java.util.TimeZone;

@SpringBootApplication
@EnableConfigServer
public class Application {
	@PostConstruct
	public void started() {
		TimeZone.setDefault(TimeZone.getTimeZone("PST"));
	}
	public static void main(String[] args) {
		SpringApplication.run(Application.class, args);
	}

}
