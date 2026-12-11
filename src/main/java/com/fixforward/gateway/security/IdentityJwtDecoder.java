package com.fixforward.gateway.security;

import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Selects an explicitly configured verifier from the signed JWT algorithm header. */
public final class IdentityJwtDecoder implements JwtDecoder {

    private final JwtDecoder rs256Decoder;
    private final JwtDecoder hs256Decoder;

    public IdentityJwtDecoder(JwtDecoder rs256Decoder, JwtDecoder hs256Decoder) {
        this.rs256Decoder = rs256Decoder;
        this.hs256Decoder = hs256Decoder;
    }

    @Override
    public Jwt decode(String token) {
        final String algorithm;
        try {
            algorithm = SignedJWT.parse(token).getHeader().getAlgorithm().getName();
        } catch (ParseException exception) {
            throw new BadJwtException("Bearer token is not a valid signed JWT", exception);
        }

        return switch (algorithm) {
            case "RS256" -> rs256Decoder.decode(token);
            case "HS256" -> {
                if (hs256Decoder == null) {
                    throw new BadJwtException("Legacy HS256 tokens are not enabled on this Gateway");
                }
                yield hs256Decoder.decode(token);
            }
            default -> throw new BadJwtException("JWT signing algorithm is not accepted");
        };
    }
}
