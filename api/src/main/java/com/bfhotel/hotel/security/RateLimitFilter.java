package com.bfhotel.hotel.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Per-address request limits, per minute, for the endpoints that work without a login. */
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW_MILLIS = 60_000;
    // Decodes the path the way Spring MVC does, so an encoded URL counts against the same limit
    private static final UrlPathHelper PATHS = new UrlPathHelper();
    private static final int MAX_TRACKED = 10_000;
    private static final Map<String, Integer> LIMITS = Map.of(
            "POST /api/v1/auth/login", 30,
            "POST /api/v1/auth/hrm", 30,
            "POST /api/v1/reservations/public", 10,
            "POST /api/v1/reservations/online-check-in", 10,
            "POST /api/v1/payments/public-slip", 10,
            "GET /api/v1/reservations/lookup", 30,
            "GET /api/v1/payments/promptpay-qr", 60
    );

    private record Window(long startedAt, int count) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimitFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String endpoint = request.getMethod() + " " + PATHS.getPathWithinApplication(request);
        Integer limit = LIMITS.get(endpoint);
        if (limit != null && hit(endpoint + " " + request.getRemoteAddr()) > limit) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"status\":429,\"message\":\"มีคำขอมากเกินไป กรุณารอสักครู่แล้วลองใหม่\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private int hit(String key) {
        long now = clock.millis();
        if (windows.size() >= MAX_TRACKED) {
            windows.values().removeIf(w -> now - w.startedAt() >= WINDOW_MILLIS);
        }
        return windows.compute(key, (k, old) -> old == null || now - old.startedAt() >= WINDOW_MILLIS
                ? new Window(now, 1)
                : new Window(old.startedAt(), old.count() + 1)).count();
    }
}
