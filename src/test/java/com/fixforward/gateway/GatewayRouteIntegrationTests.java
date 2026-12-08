package com.fixforward.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.InetSocketAddress;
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

    @Autowired
    private TestRestTemplate restTemplate;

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
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("customer-test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"name\":\"Washer\",\"serialNumber\":\"W-1\"}";

        ResponseEntity<String> response = restTemplate.exchange(
                gatewayUrl("/api/products/product-1/passport?includeHistory=true"),
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/products/product-1/passport?includeHistory=true");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer customer-test-token");
        assertThat(forwardedBody.get()).isEqualTo(body);
    }

    @Test
    void forwardsIdentityOAuth2JwksPath() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                gatewayUrl("/oauth2/jwks"), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/oauth2/jwks");
    }

    @Test
    void doesNotExposeInternalAiServiceRoutes() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                gatewayUrl("/api/v1/lifecycle-explanations"), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(forwardedPath.get()).isNull();
    }

    private String gatewayUrl(String path) {
        return "http://localhost:" + gatewayPort + path;
    }
}
