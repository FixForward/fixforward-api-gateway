package com.fixforward.gateway.security;

import java.io.IOException;

import com.fixforward.gateway.web.GatewayErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class GatewayAccessDeniedHandler implements AccessDeniedHandler {

    private final GatewayErrorWriter errors;

    public GatewayAccessDeniedHandler(GatewayErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        errors.write(request, response, HttpServletResponse.SC_FORBIDDEN,
            "FORBIDDEN", "You do not have permission to access this resource.");
    }
}
