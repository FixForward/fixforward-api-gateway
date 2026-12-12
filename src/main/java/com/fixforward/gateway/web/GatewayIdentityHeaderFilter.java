package com.fixforward.gateway.web;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/** Adds authenticated identity headers after the gateway has authenticated the bearer token. */
@Component
public class GatewayIdentityHeaderFilter implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    private final GatewayIdentityHeaderResolver resolver;

    public GatewayIdentityHeaderFilter(GatewayIdentityHeaderResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public ServerResponse filter(ServerRequest request, Handler next) throws Exception {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        ServerRequest trustedRequest = ServerRequest.from(request)
                .headers(headers -> resolver.apply(headers, authentication))
                .build();
        return next.handle(trustedRequest);
    }
}
