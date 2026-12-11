package com.fixforward.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.security.core.context.SecurityContextHolder;

class GatewayRateLimitFilterTests {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returns429WhenTokenBucketIsExhausted() throws Exception {
        GatewayRateLimitFilter filter = new GatewayRateLimitFilter(
            new GatewayErrorWriter(new ObjectMapper()), 1, 0.01);

        MockHttpServletRequest firstRequest = new MockHttpServletRequest("GET", "/api/products");
        firstRequest.setRemoteAddr("192.0.2.10");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(firstRequest, firstResponse, new MockFilterChain());
        assertThat(firstResponse.getStatus()).isEqualTo(200);

        MockHttpServletRequest secondRequest = new MockHttpServletRequest("GET", "/api/products");
        secondRequest.setRemoteAddr("192.0.2.10");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(secondRequest, secondResponse, new MockFilterChain());

        assertThat(secondResponse.getStatus()).isEqualTo(429);
        assertThat(secondResponse.getHeader("Retry-After")).isNotBlank();
        assertThat(secondResponse.getContentAsString()).contains("RATE_LIMITED");
    }

    @Test
    void doesNotRateLimitHealthProbe() throws Exception {
        GatewayRateLimitFilter filter = new GatewayRateLimitFilter(
            new GatewayErrorWriter(new ObjectMapper()), 1, 0.01);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(200);
    }
}
