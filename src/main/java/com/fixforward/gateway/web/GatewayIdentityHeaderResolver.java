package com.fixforward.gateway.web;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Replaces client-supplied identity headers with values derived from the JWT
 * authenticated by Spring Security. Downstream services may trust these
 * headers only for traffic received through the gateway.
 */
@Component
public class GatewayIdentityHeaderResolver {

    public static final String USER_ID = "X-Authenticated-User-Id";
    public static final String CUSTOMER_ID = "X-Authenticated-Customer-Id";
    public static final String TECHNICIAN_ID = "X-Authenticated-Technician-Id";
    public static final String PROVIDER_ID = "X-Authenticated-Provider-Id";
    public static final String ADMIN_ID = "X-Authenticated-Admin-Id";
    public static final String ROLES = "X-Authenticated-Roles";

    private static final Set<String> TRUSTED_IDENTITY_HEADERS = Set.of(
            USER_ID, CUSTOMER_ID, TECHNICIAN_ID, PROVIDER_ID, ADMIN_ID, ROLES);

    public void apply(HttpHeaders headers, Authentication authentication) {
        TRUSTED_IDENTITY_HEADERS.forEach(headers::remove);
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !jwtAuthentication.isAuthenticated()) {
            return;
        }

        String userId = jwtAuthentication.getToken().getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            userId = jwtAuthentication.getToken().getSubject();
        }
        if (userId == null || userId.isBlank()) {
            return;
        }

        Set<String> roles = jwtAuthentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(role -> role != null && !role.isBlank())
                // Spring Security may add non-role authorities (for example FACTOR_BEARER).
                // Only propagate actual application roles to downstream services.
                .filter(role -> role.startsWith("ROLE_")
                        || Set.of("CUSTOMER", "TECHNICIAN", "PROVIDER", "ADMIN").contains(role))
                .collect(Collectors.toUnmodifiableSet());

        headers.set(USER_ID, userId);
        if (!roles.isEmpty()) {
            headers.set(ROLES, String.join(",", roles));
        }
        if (hasRole(roles, "CUSTOMER")) {
            headers.set(CUSTOMER_ID, userId);
        }
        // Provider/technician entity IDs are not interchangeable with the Identity userId.
        // Only forward these entity identifiers when Identity explicitly includes the linked claim.
        String technicianId = jwtAuthentication.getToken().getClaimAsString("technicianId");
        if (hasRole(roles, "TECHNICIAN") && technicianId != null && !technicianId.isBlank()) {
            headers.set(TECHNICIAN_ID, technicianId);
        }
        String providerId = jwtAuthentication.getToken().getClaimAsString("providerId");
        if (hasRole(roles, "PROVIDER") && providerId != null && !providerId.isBlank()) {
            headers.set(PROVIDER_ID, providerId);
        }
        if (hasRole(roles, "ADMIN")) {
            headers.set(ADMIN_ID, userId);
        }
    }

    private boolean hasRole(Set<String> roles, String role) {
        return roles.contains(role) || roles.contains("ROLE_" + role);
    }
}
