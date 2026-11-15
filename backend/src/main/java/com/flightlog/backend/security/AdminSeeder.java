package com.flightlog.backend.security;

import com.flightlog.backend.auth.PasswordLimits;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import com.flightlog.backend.user.UserRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("!dev")
public class AdminSeeder implements ApplicationRunner {
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;

    public AdminSeeder(UserAccountRepository userRepository, PasswordEncoder passwordEncoder,
            @Value("${flightlog.bootstrap-admin.username:}") String username,
            @Value("${flightlog.bootstrap-admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!PasswordLimits.isWithinUtf8ByteLimit(password)) {
            throw new IllegalStateException("Invalid bootstrap-admin password: must not exceed 72 UTF-8 bytes");
        }
        if (!username.isBlank() && !password.isBlank() && userRepository.findByUsername(username).isEmpty()) {
            userRepository.save(new UserAccount(username, passwordEncoder.encode(password), UserRole.ADMIN));
        }
    }
}