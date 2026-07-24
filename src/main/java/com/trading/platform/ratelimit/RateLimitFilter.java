package com.trading.platform.ratelimit;

import io.github.resilience4j.ratelimiter.RateLimiter;

import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * PER-USER RATE LIMIT FILTER
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Limits API requests PER USER (by IP) to prevent abuse.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "How do you prevent API abuse?"
 * A: "Per-user rate limiting with token bucket algorithm.
 * Each user (identified by IP) gets 100 requests per minute."
 *
 * Q: "Why per-user instead of global?"
 * A: "Global rate limit is unfair — one abusive user would block everyone.
 * Per-user ensures each user has their own independent bucket."
 *
 * Q: "How do you identify users?"
 * A: "By IP address, with X-Forwarded-For support for proxied requests."
 *
 * Q: "Memory concern with many users?"
 * A: "ConcurrentHashMap is efficient. In production, you'd add TTL-based
 * eviction or use a distributed limiter (Redis + Lua script)."
 *
 * TOKEN BUCKET ALGORITHM (per user):
 * -----------------------------------
 * Each IP gets its own bucket (100 tokens)
 * Each request takes 1 token
 * Tokens refill at 100/minute
 * If bucket empty → 429 Too Many Requests (only for that user)
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Component
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiterRegistry rateLimiterRegistry;

    // Per-user rate limiters: IP → RateLimiter
    private final ConcurrentHashMap<String, RateLimiter> userRateLimiters = new ConcurrentHashMap<>();

    public RateLimitFilter(RateLimiterRegistry rateLimiterRegistry) {
        this.rateLimiterRegistry = rateLimiterRegistry;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // Only rate limit order-related endpoints
        // Don't rate limit health checks, docs, or market data
        if (shouldRateLimit(path)) {
            String clientIp = getClientIp(request);

            // Get or create a rate limiter for this specific user/IP
            RateLimiter userLimiter = userRateLimiters.computeIfAbsent(clientIp,
                    ip -> rateLimiterRegistry.rateLimiter("orderApi-" + ip));

            try {
                // Try to acquire a permit from THIS USER'S rate limiter
                RateLimiter.waitForPermission(userLimiter);

                // Permit acquired - continue with request
                filterChain.doFilter(request, response);

            } catch (RequestNotPermitted ex) {
                // Rate limit exceeded for THIS USER only
                log.warn("⛔ Rate limit exceeded for IP: {}, path: {}",
                        clientIp, path);

                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType("application/json");

                // Include Retry-After header (best practice)
                response.setHeader("Retry-After", "60");

                response.getWriter().write("""
                        {
                            "error": "Too Many Requests",
                            "message": "Rate limit exceeded. Please wait before retrying.",
                            "retryAfterSeconds": 60
                        }
                        """);
            }
        } else {
            // Not a rate-limited endpoint - pass through
            filterChain.doFilter(request, response);
        }
    }

    /**
     * Determine which endpoints should be rate limited.
     * We only limit write operations that could be abused.
     */
    private boolean shouldRateLimit(String path) {
        return path.contains("/orders") ||
                path.contains("/portfolio");
    }

    /**
     * Get client IP address, handling proxies.
     */
    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            // X-Forwarded-For can contain multiple IPs; take the first
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
