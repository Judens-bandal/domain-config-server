package com.cre.config.server;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.FileSystemUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.server.git.default-label=main",
        "CONFIG_SERVER_USERNAME=test-client",
        "CONFIG_SERVER_PASSWORD=test-password",
        "CONFIG_SERVER_MAIN_USERNAME=main-client",
        "CONFIG_SERVER_MAIN_PASSWORD=main-password",
        "CONFIG_GIT_USERNAME=test",
        "CONFIG_GIT_PASSWORD=test"
})
class GitBranchTests {
    private static Path repository;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void repository(DynamicPropertyRegistry registry) throws Exception {
        repository = Files.createTempDirectory("config-server-test-");
        try (Git git = Git.init().setDirectory(repository.toFile()).setInitialBranch("main").call()) {
            Files.writeString(repository.resolve("worker-02.yml"), "BRANCH: MAIN\n");
            git.add().addFilepattern("worker-02.yml").call();
            git.commit().setMessage("main").setAuthor("Test", "test@example.invalid").call();
            git.checkout().setCreateBranch(true).setName("dev").call();
            Files.writeString(repository.resolve("worker-02.yml"), "BRANCH: DEV\n");
            git.add().addFilepattern("worker-02.yml").call();
            git.commit().setMessage("dev").setAuthor("Test", "test@example.invalid").call();
        }
        registry.add("spring.cloud.config.server.git.uri", () -> repository.toUri().toString());
    }

    @AfterAll
    static void cleanup() throws IOException {
        if (repository != null) {
            FileSystemUtils.deleteRecursively(repository);
        }
    }

    @Test
    void authorizedRequestsReadTheSelectedGitBranch() throws Exception {
        HttpResponse<String> main = fetch("/worker-02/dev", "main-client:main-password");
        assertEquals(200, main.statusCode());
        assertTrue(main.body().contains("\"BRANCH\":\"MAIN\""));

        HttpResponse<String> dev = fetch("/worker-02/dev/dev", "test-client:test-password");
        assertEquals(200, dev.statusCode());
        assertTrue(dev.body().contains("\"BRANCH\":\"DEV\""));
        assertEquals(403, fetch("/worker-02/dev/main", "test-client:test-password").statusCode());
        assertEquals(403, fetch("/worker-02/dev/dev", "main-client:main-password").statusCode());
    }

    private HttpResponse<String> fetch(String path, String credentials) throws Exception {
        String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Basic " + encoded)
                .GET()
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
