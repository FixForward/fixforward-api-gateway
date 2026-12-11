package com.fixforward.gateway.web;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Per-instance token-bucket protection for public ingress. Use an edge/API
 * management rate limiter for globally coordinated limits across replicas.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class GatewayRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_BUCKETS = 10_000;
    private static final long IDLE_EXPIRY_NANOS = TimeUnit.MINUTES.toNanos(10);

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final GatewayErrorWriter errors;
    private final int capacity;
    private final double refillTokensPerSecond;

    public GatewayRateLimitFilter(
            GatewayErrorWriter errors,
            @Value("${fixforward.rate-limit.capacity:120}") int capacity,
            @Value("${fixforward.rate-limit.refill-tokens-per-second:2}") double refillTokensPerSecond) {
        if (capacity < 1 || refillTokensPerSecond <= 0) {
            throw new IllegalArgumentException("Rate-limit capacity and refill rate must be positive");
        }
        this.errors = errors;
        this.capacity = capacity;
        this.refillTokensPerSecond = refillTokensPerSecond;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/actuator/health") || path.startsWith("/actuator/health/")
            || path.equals("/actuator/info");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String key = rateLimitKey(request);
        long now = System.nanoTime();

        Bucket bucket = buckets.get(key);
        if (bucket == null) {
            if (buckets.size() >= MAX_BUCKETS) {
                buckets.entrySet().removeIf(entry -> now - entry.getValue().lastTouchedNanos > IDLE_EXPIRY_NANOS);
            }
            if (buckets.size() >= MAX_BUCKETS) {
                response.setHeader("Retry-After", "60");
                errors.write(request, response, 429, "RATE_LIMITED",
                    "The Gateway is temporarily limiting requests. Please retry later.");
                return;
            }
            Bucket candidate = new Bucket(capacity, now);
            Bucket existing = buckets.putIfAbsent(key, candidate);
            bucket = existing == null ? candidate : existing;
        }

        long retryAfterNanos = bucket.tryConsume(now, capacity, refillTokensPerSecond);
        if (retryAfterNanos > 0) {
            long retrySeconds = Math.max(1, (long) Math.ceil(retryAfterNanos / 1_000_000_000.0));
            response.setHeader("Retry-After", Long.toString(retrySeconds));
            errors.write(request, response, 429, "RATE_LIMITED",
                "The Gateway request limit has been reached. Please retry later.");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String rateLimitKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getName() != null && !authentication.getName().equals("anonymousUser")) {
            return "user:" + authentication.getName();
        }
        return "ip:" + request.getRemoteAddr();
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillNanos;
        private volatile long lastTouchedNanos;

        private Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.lastRefillNanos = now;
            this.lastTouchedNanos = now;
        }

        private synchronized long tryConsume(long now, int capacity, double refillRate) {
            long elapsed = Math.max(0, now - lastRefillNanos);
            tokens = Math.min(capacity, tokens + elapsed / 1_000_000_000.0 * refillRate);
            lastRefillNanos = now;
            lastTouchedNanos = now;
            if (tokens >= 1) {
                tokens -= 1;
                return 0;
            }
            return (long) Math.ceil((1 - tokens) / refillRate * 1_000_000_000.0);
        }
    }
}
