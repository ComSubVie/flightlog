package com.flightlog.backend.security;

import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final int BEARER_PREFIX_LENGTH = 7;
    private final JwtService jwtService;
    private final UserAccountRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserAccountRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(BEARER_PREFIX_LENGTH);
            String username = jwtService.username(token);
            Long version = jwtService.version(token);
            Long sessionEpoch = jwtService.sessionEpoch(token);
            if (hasCompleteIdentity(username, version, sessionEpoch)) {
                userRepository.findByUsername(username)
                        .filter(user -> user.getVersion() != null && user.getVersion().equals(version)
                                && user.getSessionEpoch() == sessionEpoch)
                        .ifPresent(this::authenticate);
            }
        }
        chain.doFilter(request, response);
    }

    private boolean hasCompleteIdentity(String username, Long version, Long sessionEpoch) {
        return username != null && version != null && sessionEpoch != null;
    }

    private void authenticate(UserAccount user) {
        var authority = new SimpleGrantedAuthority("ROLE_" + user.getRole().name());
        var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}