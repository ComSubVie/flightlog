package com.flightlog.backend.user;

import com.flightlog.backend.common.web.ApiException;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class UserIdentifierPolicy {
    private final UserAccountRepository userRepository;

    public UserIdentifierPolicy(UserAccountRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Optional<UserAccount> resolveLogin(String identifier) {
        return userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmailIgnoreCase(identifier));
    }

    public void requireAvailable(String username, String email, Long currentUserId) {
        requireUsernameAvailable(username, currentUserId);
        if (email != null) {
            requireEmailAvailable(email, currentUserId);
            requireNoCrossFieldCollision(username, email, currentUserId);
        }
    }

    private void requireUsernameAvailable(String username, Long currentUserId) {
        userRepository.findByUsername(username)
                .filter(user -> !sameUser(user, currentUserId))
                .ifPresent(user -> {
                    throw ApiException.conflict("Username is already in use");
                });
    }

    private void requireEmailAvailable(String email, Long currentUserId) {
        userRepository.findByEmailIgnoreCase(email)
                .filter(user -> !sameUser(user, currentUserId))
                .ifPresent(user -> {
                    throw ApiException.conflict("Email is already in use");
                });
    }

    private void requireNoCrossFieldCollision(String username, String email, Long currentUserId) {
        userRepository.findByUsernameIgnoreCase(email)
                .filter(user -> !sameUser(user, currentUserId))
                .ifPresent(user -> {
                    throw ApiException.conflict("Email conflicts with an existing username");
                });
        userRepository.findByEmailIgnoreCase(username)
                .filter(user -> !sameUser(user, currentUserId))
                .ifPresent(user -> {
                    throw ApiException.conflict("Username conflicts with an existing email");
                });
    }

    public String normalizedEmail(String email) {
        return email == null || email.isBlank() ? null : email.trim();
    }

    private boolean sameUser(UserAccount user, Long currentUserId) {
        return currentUserId != null && user.getId().equals(currentUserId);
    }
}
