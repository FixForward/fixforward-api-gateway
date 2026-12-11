package com.fixforward.gateway.web;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
public class GatewayExceptionHandler {

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGatewayException(
            Exception exception, HttpServletRequest request) {
        boolean upstreamUnavailable = hasUpstreamConnectionFailure(exception);
        HttpStatus status = upstreamUnavailable ? HttpStatus.BAD_GATEWAY : HttpStatus.INTERNAL_SERVER_ERROR;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", upstreamUnavailable ? "UPSTREAM_UNAVAILABLE" : "GATEWAY_ERROR");
        body.put("message", upstreamUnavailable
            ? "A downstream service could not be reached."
            : "The Gateway could not complete the request.");
        body.put("path", request.getRequestURI());
        Object requestId = request.getAttribute(GatewayRequestIdFilter.REQUEST_ID_ATTRIBUTE);
        if (requestId != null) {
            body.put("requestId", requestId.toString());
        }
        return ResponseEntity.status(status).body(body);
    }

    private boolean hasUpstreamConnectionFailure(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof ConnectException || current instanceof SocketTimeoutException
                    || current instanceof ResourceAccessException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
