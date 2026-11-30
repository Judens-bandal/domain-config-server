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
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.profiles.active=native",
		"spring.cloud.config.server.native.search-locations=classpath:/test-config",
		"spring.cloud.config.server.git.default-label=main",
		"CONFIG_SERVER_USERNAME=test-client",
		"CONFIG_SERVER_PASSWORD=test-password",
		"CONFIG_SERVER_MAIN_USERNAME=main-client",
		"CONFIG_SERVER_MAIN_PASSWORD=main-password"
})
class ApplicationTests {

	@LocalServerPort
	private int port;

	private final HttpClient client = HttpClient.newHttpClient();

	@Test
	void configRequiresValidCredentials() throws Exception {
		assertEquals(401, fetchConfig("/worker-02/dev", null).statusCode());
		assertEquals(401, fetchConfig("/worker-02/dev", "test-client:wrong-password").statusCode());
		HttpResponse<String> response = fetchConfig("/worker-02/dev", "main-client:main-password");
		assertEquals(200, response.statusCode());
		assertTrue(response.body().contains("\"DB_HOST\":\"localhost\""));
	}

	@Test
	void credentialsAreRestrictedToTheirBranch() throws Exception {
		String dev = "test-client:test-password";
		String main = "main-client:main-password";
		assertEquals(403, fetchConfig("/worker-02/dev", dev).statusCode());
		assertEquals(200, fetchConfig("/worker-02/dev", main).statusCode());
		assertEquals(200, fetchConfig("/worker-02/dev/dev", dev).statusCode());
		assertEquals(403, fetchConfig("/worker-02/dev/dev", main).statusCode());
		assertEquals(200, fetchConfig("/worker-02/dev/main", main).statusCode());
		assertEquals(403, fetchConfig("/worker-02/dev/main", dev).statusCode());
		assertEquals(403, fetchConfig("/worker-02/dev/other", dev).statusCode());
		assertEquals(403, fetchConfig("/worker-02-dev.yml/main", dev).statusCode());
		assertEquals(403, fetchConfig("/worker-02/dev/main/application.yml", dev).statusCode());
	}

	private HttpResponse<String> fetchConfig(String path, String credentials) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + path))
				.GET();
		if (credentials != null) {
			String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
			request.header("Authorization", "Basic " + encoded);
		}
		return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}
}
