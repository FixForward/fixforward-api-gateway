package com.fixforward.gateway.web;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/** Adds trusted identity headers to downstream requests after gateway authentication. */
@Component
public class GatewayIdentityHeaderFilter implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    private final GatewayIdentityHeaderResolver resolver;

    public GatewayIdentityHeaderFilter(GatewayIdentityHeaderResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public ServerResponse filter(ServerRequest request, HandlerFunction<ServerResponse> next) throws Exception {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        ServerRequest trustedRequest = ServerRequest.from(request)
                .headers(headers -> resolver.apply(headers, authentication))
                .build();
        return next.handle(trustedRequest);
    }
}
