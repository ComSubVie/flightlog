package com.flightlog.backend.auth;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.JwtService;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserIdentifierPolicy;
import com.flightlog.backend.user.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final UserIdentifierPolicy identifierPolicy;

    public AuthService(UserAccountRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
            AuditService auditService, UserIdentifierPolicy identifierPolicy) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.identifierPolicy = identifierPolicy;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = identifierPolicy.normalizedEmail(request.email());
        identifierPolicy.requireAvailable(request.username(), email, null);
        UserAccount user = userRepository.save(new UserAccount(request.username(), request.name(), email,
                passwordEncoder.encode(request.password()), UserRole.PILOT));
        auditService.record(EntityType.USER, user.getId(), "USER_REGISTERED", "User registered", user.getUsername());
        return response(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        UserAccount user = identifierPolicy.resolveLogin(request.username())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        return response(user);
    }

    private AuthResponse response(UserAccount user) {
        return new AuthResponse(jwtService.createToken(user.getUsername(), user.getVersion(), user.getSessionEpoch()),
                "Bearer",
                jwtService.getExpirationSeconds(), user.getId(), user.getUsername(), user.getRole());
    }
}