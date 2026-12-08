package com.fixforward.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Restricts browser cross-origin access to the configured frontend origin(s). */
@Configuration
public class GatewayCorsConfiguration implements WebMvcConfigurer {
    private final String[] allowedOrigins;

    public GatewayCorsConfiguration(
            @Value("${fixforward.cors.allowed-origins:http://localhost:5173}") String origins) {
        this.allowedOrigins = origins == null ? new String[0]
                : java.util.Arrays.stream(origins.split(","))
                    .map(String::trim).filter(value -> !value.isBlank()).toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "Accept", "X-Request-ID")
                .exposedHeaders("Location", "X-Request-ID")
                .allowCredentials(false)
                .maxAge(3600);
    }
}
