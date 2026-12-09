package com.fixforward.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LifecycleRouteTests {

    private static final AtomicReference<String> upstreamPath = new AtomicReference<>();
    private static final AtomicReference<String> upstreamAuthorization = new AtomicReference<>();
    private static HttpServer upstream;

    @LocalServerPort
    int gatewayPort;

    @DynamicPropertySource
    static void lifecycleServiceUri(DynamicPropertyRegistry registry) {
        try {
            upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            upstream.createContext("/", LifecycleRouteTests::respondFromUpstream);
            upstream.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start the gateway route test server.", exception);
        }
        registry.add("LIFECYCLE_SERVICE_URI",
                () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) {
            upstream.stop(0);
        }
    }

    @Test
    void forwardsLifecycleRequestsAndCustomerAuthorization() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + gatewayPort + "/api/v1/lifecycle-assessments?limit=5"))
                .header("Authorization", "Bearer customer-test-token")
                .GET()
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
        assertEquals("{\"service\":\"lifecycle\"}", response.body());
        assertEquals("/api/v1/lifecycle-assessments?limit=5", upstreamPath.get());
        assertEquals("Bearer customer-test-token", upstreamAuthorization.get());
    }

    private static void respondFromUpstream(HttpExchange exchange) throws IOException {
        upstreamPath.set(exchange.getRequestURI().getRawPath() + "?" + exchange.getRequestURI().getRawQuery());
        upstreamAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        byte[] response = "{\"service\":\"lifecycle\"}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        try (var body = exchange.getResponseBody()) {
            body.write(response);
        }
    }
}
