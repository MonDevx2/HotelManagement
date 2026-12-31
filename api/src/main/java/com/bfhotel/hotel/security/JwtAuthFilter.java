package com.bfhotel.hotel.security;

import com.bfhotel.hotel.domain.User;
import com.bfhotel.hotel.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository userRepo;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepo) {
        this.jwtService = jwtService;
        this.userRepo = userRepo;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            Map<String, Object> claims = jwtService.parseAndValidate(token);
            if (claims != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                User user = currentUser(claims);
                if (user != null) {
                    var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().getCode()));
                    var auth = new UsernamePasswordAuthenticationToken(user.getUsername(), claims, authorities);
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    /** The account as it is now: a disabled account or a revoked token gets no access, and the role is the live one. */
    private User currentUser(Map<String, Object> claims) {
        if (!(claims.get("uid") instanceof Number uid) || !(claims.get("ver") instanceof Number version)) {
            return null;
        }
        return userRepo.findById(uid.longValue())
                .filter(User::isActive)
                .filter(u -> u.getTokenVersion() == version.intValue())
                .orElse(null);
    }
}
