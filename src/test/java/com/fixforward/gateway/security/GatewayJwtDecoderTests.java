package com.fixforward.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class GatewayJwtDecoderTests {

    private static final String ISSUER = "https://identity.fixforward.test";
    private static final String AUDIENCE = "fixforward-api";
    private static RSAKey signingKey;
    private static HttpServer jwksServer;
    private static JwtDecoder decoder;

    @BeforeAll
    static void startJwksServer() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("gateway-test-key").generate();
        String jwks = new JWKSet(signingKey.toPublicJWK()).toString();
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/oauth2/jwks", exchange -> {
            byte[] body = jwks.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        jwksServer.start();
        String jwksUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/oauth2/jwks";
        decoder = new GatewaySecurityConfiguration().gatewayJwtDecoder(jwksUri, ISSUER, AUDIENCE, "");
    }

    @AfterAll
    static void stopJwksServer() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    void acceptsValidIdentityIssuedRs256Token() throws Exception {
        var jwt = decoder.decode(token(ISSUER, AUDIENCE, Instant.now().plusSeconds(120)));
        assertThat(jwt.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(jwt.getAudience()).contains(AUDIENCE);
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        String token = token("https://attacker.example", AUDIENCE, Instant.now().plusSeconds(120));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(Exception.class);
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        String token = token(ISSUER, "another-api", Instant.now().plusSeconds(120));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(Exception.class);
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        String token = token(ISSUER, AUDIENCE, Instant.now().minusSeconds(120));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(Exception.class);
    }


    @Test
    void acceptsLegacyHs256OnlyWhenExplicitSecretIsConfigured() throws Exception {
        byte[] secret = new byte[32];
        java.util.Arrays.fill(secret, (byte) 7);
        JwtDecoder legacyDecoder = new GatewaySecurityConfiguration().gatewayJwtDecoder(
            "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/oauth2/jwks",
            ISSUER, AUDIENCE, Base64.getEncoder().encodeToString(secret));
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .issuer(ISSUER).subject("legacy-customer@example.test").audience(AUDIENCE)
            .issueTime(Date.from(now.minusSeconds(5)))
            .expirationTime(Date.from(now.plusSeconds(120))).build();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        token.sign(new MACSigner(secret));
        assertThat(legacyDecoder.decode(token.serialize()).getSubject())
            .isEqualTo("legacy-customer@example.test");
    }

    private static String token(String issuer, String audience, Instant expiresAt) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .issuer(issuer)
            .subject("customer@example.test")
            .audience(audience)
            .issueTime(Date.from(now.minusSeconds(5)))
            .expirationTime(Date.from(expiresAt))
            .build();
        SignedJWT jwt = new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(signingKey.toPrivateKey()));
        return jwt.serialize();
    }
}
