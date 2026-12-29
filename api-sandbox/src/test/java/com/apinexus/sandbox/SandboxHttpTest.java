package com.apinexus.sandbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SandboxHttpTest {
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private String token;

    private String call(String method, String path, String body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/" + path))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = client.send(builder.method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode(), method + " " + path);
        return response.body();
    }

    @BeforeEach void reset() throws Exception {
        call("POST", "reset", "", 204);
    }

    @ParameterizedTest
    @ValueSource(strings = {"users", "products", "orders"})
    void crudAndLiveShape(String resource) throws Exception {
        var seed = json.readTree(call("GET", resource + "/1", "", 200));
        var fixture = Path.of("..", "mock-specifications", resource.equals("users") ? "sandbox/users" : resource,
                "v1.yaml");
        var schema = new YAMLMapper().readTree(fixture.toFile()).path("paths")
                .path("/api/v1/" + resource + "/{id}").at("/get/responses/200/content/application~1json/schema/properties");
        assertTrue(schema.size() > 0);
        assertEquals(schema.size(), seed.size());
        schema.properties().forEach(field -> {
            var actual = seed.path(field.getKey());
            assertTrue(field.getValue().path("type").asText().equals("integer")
                    ? actual.isIntegralNumber() : actual.isTextual());
        });
        String body = switch (resource) {
            case "users" -> "{\"name\":\"Test\",\"email\":\"test@example.invalid\"}";
            case "products" -> "{\"name\":\"Book\",\"priceCents\":100}";
            default -> "{\"userId\":1,\"productId\":1,\"quantity\":4}";
        };
        var created = json.readTree(call("POST", resource, body, 201));
        assertEquals(2, created.path("id").asInt());
        assertEquals(2, json.readTree(call("GET", resource, "", 200)).size());
        String changed = body.replace("Test", "Edited").replace("100", "200").replace(":4", ":5");
        var updated = json.readTree(call("PUT", resource + "/2", changed, 200));
        assertNotEquals(created, updated);
        assertEquals(updated, json.readTree(call("GET", resource + "/2", "", 200)));
        call("DELETE", resource + "/2", "", 204);
        call("GET", resource + "/2", "", 404);
        call("PUT", resource + "/2", changed, 404);
        call("POST", resource, "{}", 400);
    }

    @Test void referencesAndValidation() throws Exception {
        call("DELETE", "users/1", "", 409);
        call("DELETE", "products/1", "", 409);
        call("POST", "users", "{\"name\":\"Demo\",\"email\":\"orbit@example.invalid\"}", 409);
        call("POST", "orders", "{\"userId\":1,\"productId\":999,\"quantity\":1}", 400);
        call("POST", "products", "{\"name\":\"Book\",\"priceCents\":1.25}", 400);
        call("POST", "products", "{\"name\":\"Book\",\"priceCents\":-1}", 400);
        call("DELETE", "orders/1", "", 204);
        call("DELETE", "users/1", "", 204);
        reset();
        call("GET", "users/1", "", 200);
    }

    @Test void sandboxOnlySession() throws Exception {
        String body = "{\"email\":\"orbit@example.invalid\",\"password\":\"demo-only\"}";
        call("GET", "profile", "", 401);
        token = "unrelated";
        call("GET", "profile", "", 401);
        call("POST", "login", body.replace("demo-only", "incorrect"), 401);
        token = json.readTree(call("POST", "login", body, 200)).get("accessToken").asText();
        assertEquals(call("GET", "users/1", "", 200), call("GET", "profile", "", 200));
        reset();
        call("GET", "profile", "", 401);
    }

    @Test void controlledFailures() throws Exception {
        for (int status : List.of(400, 401, 403, 404, 429, 500))
            assertEquals(status, json.readTree(call("GET", "simulate/" + status, "", status)).get("status").asInt());
        assertEquals("", call("GET", "simulate/empty", "", 204));
        String malformed = call("GET", "simulate/invalid-json", "", 200);
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class, () -> json.readTree(malformed));
        call("GET", "simulate/delay?ms=5001", "", 400);
        call("GET", "simulate/delay?ms=-1", "", 400);
        long start = System.nanoTime();
        call("GET", "simulate/delay?ms=50", "", 200);
        assertTrue(System.nanoTime() - start >= 45_000_000);
    }
}
