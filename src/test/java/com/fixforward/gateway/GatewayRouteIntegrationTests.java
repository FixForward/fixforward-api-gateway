package com.fixforward.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRouteIntegrationTests {
    private static final AtomicReference<String> forwardedPath = new AtomicReference<>();
    private static final AtomicReference<String> forwardedAuthorization = new AtomicReference<>();
    private static final AtomicReference<String> forwardedBody = new AtomicReference<>();
    private static final HttpServer upstream;
    private static final int upstreamPort;

    static {
        try {
            upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            upstream.createContext("/", exchange -> {
                forwardedPath.set(exchange.getRequestURI().toString());
                forwardedAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                forwardedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response = "{\"status\":\"forwarded\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(response);
                }
            });
            upstream.start();
            upstreamPort = upstream.getAddress().getPort();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @LocalServerPort
    private int gatewayPort;

    @DynamicPropertySource
    static void routeDestinations(DynamicPropertyRegistry registry) {
        String destination = "http://127.0.0.1:" + upstreamPort;
        registry.add("fixforward.routes.identity", () -> destination);
        registry.add("fixforward.routes.product", () -> destination);
        registry.add("fixforward.routes.document", () -> destination);
        registry.add("fixforward.routes.repair", () -> destination);
        registry.add("fixforward.routes.quotation", () -> destination);
        registry.add("fixforward.routes.lifecycle", () -> destination);
    }

    @AfterAll
    static void stopUpstream() {
        upstream.stop(0);
    }

    @BeforeEach
    void resetCapture() {
        forwardedPath.set(null);
        forwardedAuthorization.set(null);
        forwardedBody.set(null);
    }

    @Test
    void forwardsProductRequestPathQueryBodyAndCustomerBearerToken() {
        String body = "{\"name\":\"Washer\",\"serialNumber\":\"W-1\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        gatewayUrl("/api/products/product-1/passport?includeHistory=true")))
                .header("Authorization", "Bearer customer-test-token")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/products/product-1/passport?includeHistory=true");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer customer-test-token");
        assertThat(forwardedBody.get()).isEqualTo(body);
    }

    @Test
    void forwardsIdentityOAuth2JwksPath() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/oauth2/jwks"))).GET().build());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/oauth2/jwks");
    }

    @Test
    void allowsConfiguredFrontendCorsPreflight() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(gatewayUrl("/api/products")))
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isIn(200, 204);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:5173");
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void doesNotExposeInternalAiServiceRoutes() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/api/v1/lifecycle-explanations"))).GET().build());
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(forwardedPath.get()).isNull();
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception exception) {
            throw new AssertionError("Gateway request failed", exception);
        }
    }

    private String gatewayUrl(String path) {
        return "http://localhost:" + gatewayPort + path;
    }
}
