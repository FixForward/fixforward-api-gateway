package com.fixforward.gateway.security;

import java.io.IOException;

import com.fixforward.gateway.web.GatewayErrorWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
public class GatewayAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final GatewayErrorWriter errors;

    public GatewayAuthenticationEntryPoint(GatewayErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException, ServletException {
        errors.write(request, response, HttpServletResponse.SC_UNAUTHORIZED,
            "UNAUTHORIZED", "Authentication is required or the supplied token is invalid.");
    }
}
