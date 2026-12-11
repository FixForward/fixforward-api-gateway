package com.fixforward.gateway.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GatewayRequestIdFilterTests {

    private final GatewayRequestIdFilter filter = new GatewayRequestIdFilter();

    @Test
    void preservesSafeCallerRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        request.addHeader("X-Request-ID", "client-trace_123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader("X-Request-ID")).isEqualTo("client-trace_123");
        assertThat(request.getAttribute(GatewayRequestIdFilter.REQUEST_ID_ATTRIBUTE))
            .isEqualTo("client-trace_123");
    }

    @Test
    void replacesUnsafeCallerRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        request.addHeader("X-Request-ID", "bad\r\nInjected: yes");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader("X-Request-ID"))
            .matches("[0-9a-fA-F-]{36}");
    }
}
