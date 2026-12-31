package com.bfhotel.hotel.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Lets the BF-property server, and nobody else, call /api/v1/partner. Closed while no key is set. */
public class PartnerKeyFilter extends OncePerRequestFilter {
    private static final UrlPathHelper PATHS = new UrlPathHelper();
    private static final int MIN_KEY_LENGTH = 32;
    private final byte[] key;

    public PartnerKeyFilter(String key) {
        String trimmed = key.trim();
        if (!trimmed.isEmpty() && trimmed.length() < MIN_KEY_LENGTH) {
            throw new IllegalStateException("PARTNER_API_KEY must be at least " + MIN_KEY_LENGTH
                    + " characters. Generate one with: openssl rand -hex 32");
        }
        this.key = trimmed.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !PATHS.getPathWithinApplication(request).startsWith("/api/v1/partner/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (key.length == 0) {
            refuse(response, 404, "ยังไม่ได้เปิดให้ระบบอื่นจอง");
            return;
        }
        String sent = request.getHeader("X-Partner-Key");
        if (sent == null || !MessageDigest.isEqual(key, sent.getBytes(StandardCharsets.UTF_8))) {
            refuse(response, 401, "partner key ไม่ถูกต้อง");
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "bf-property", null, List.of(new SimpleGrantedAuthority("ROLE_PARTNER"))));
        chain.doFilter(request, response);
    }

    private static void refuse(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":" + status + ",\"message\":\"" + message + "\"}");
    }
}
