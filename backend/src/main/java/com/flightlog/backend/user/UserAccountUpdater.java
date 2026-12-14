package com.flightlog.backend.user;

import com.flightlog.backend.audit.AuditService;
import com.flightlog.backend.auth.PasswordLimits;
import com.flightlog.backend.common.engagement.EntityType;
import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.security.AccessPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserAccountUpdater {
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 100;
    private final UserAccountRepository userRepository;
    private final AccessPolicy accessPolicy;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;
    private final UserIdentifierPolicy identifierPolicy;

    UserAccountUpdater(UserAccountRepository userRepository, AccessPolicy accessPolicy, AuditService auditService,
            PasswordEncoder passwordEncoder, UserIdentifierPolicy identifierPolicy) {
        this.userRepository = userRepository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
        this.identifierPolicy = identifierPolicy;
    }

    @Transactional
    UserResponse update(Long id, UserUpdateRequest request) {
        UserAccount user = userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        requireNotLastAdministratorDemotion(user, request.role());
        validatePassword(request.password());
        String email = identifierPolicy.normalizedEmail(request.email());
        identifierPolicy.requireAvailable(request.username(), email, user.getId());

        boolean usernameChanged = !request.username().equals(user.getUsername());
        boolean emailChanged = !Objects.equals(email, user.getEmail());
        boolean roleChanged = request.role() != user.getRole();
        boolean passwordChanged = request.password() != null && !request.password().isBlank();
        boolean nameChanged = !request.name().equals(user.getName());

        user.restoreIdentity(request.username(), request.name(), email,
                passwordChanged ? passwordEncoder.encode(request.password()) : user.getPasswordHash(), request.role());
        if (usernameChanged || emailChanged || roleChanged || passwordChanged) {
            user.invalidateSessions();
        }
        auditService.record(EntityType.USER, id, "USER_UPDATED", summary(nameChanged, usernameChanged, emailChanged,
                roleChanged, passwordChanged));
        return UserResponse.from(user);
    }

    private void requireNotLastAdministratorDemotion(UserAccount user, UserRole requestedRole) {
        UserAccount actor = accessPolicy.currentUser();
        if (actor != null && actor.getId().equals(user.getId())
                && user.getRole() == UserRole.ADMIN && requestedRole != UserRole.ADMIN
                && userRepository.countByRole(UserRole.ADMIN) == 1) {
            throw ApiException.conflict("The last administrator cannot demote themselves");
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw ApiException.badRequest("Password must be 8 to 100 characters", "password",
                    "Password must be 8 to 100 characters");
        }
        if (!PasswordLimits.isWithinUtf8ByteLimit(password)) {
            throw ApiException.badRequest("Password must not exceed 72 UTF-8 bytes", "password",
                    "Password must not exceed 72 UTF-8 bytes");
        }
    }

    private String summary(boolean nameChanged, boolean usernameChanged, boolean emailChanged, boolean roleChanged,
            boolean passwordChanged) {
        List<String> changes = new ArrayList<>();
        if (nameChanged) {
            changes.add("name");
        }
        if (usernameChanged) {
            changes.add("username");
        }
        if (emailChanged) {
            changes.add("email");
        }
        if (roleChanged) {
            changes.add("role");
        }
        if (passwordChanged) {
            changes.add("password");
        }
        return changes.isEmpty() ? "No fields changed" : "Updated " + String.join(", ", changes);
    }
}
