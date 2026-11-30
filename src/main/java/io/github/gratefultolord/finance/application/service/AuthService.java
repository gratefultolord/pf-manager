package io.github.gratefultolord.finance.application.service;

import java.util.Objects;

import io.github.gratefultolord.finance.core.exception.AuthenticationException;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;

public final class AuthService {
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 128;
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;

    public AuthService(UserRepository userRepository, PasswordHasher passwordHasher) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher must not be null");
    }

    public User register(String username, char[] password) {
        String normalizedUsername = User.normalizeUsername(username);
        validatePassword(password);
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("username already exists: " + normalizedUsername);
        }

        String passwordHash = passwordHasher.hash(password);
        User user = User.create(normalizedUsername, passwordHash);
        userRepository.save(user);
        return user;
    }

    public User login(String username, char[] password) {
        String normalizedUsername = User.normalizeUsername(username);
        Objects.requireNonNull(password, "password must not be null");

        User user = userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new AuthenticationException(INVALID_CREDENTIALS_MESSAGE));
        if (!passwordHasher.verify(password, user.getPasswordHash())) {
            throw new AuthenticationException(INVALID_CREDENTIALS_MESSAGE);
        }
        return user;
    }

    private static void validatePassword(char[] password) {
        Objects.requireNonNull(password, "password must not be null");
        if (password.length < MIN_PASSWORD_LENGTH || password.length > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("password length must be between " + MIN_PASSWORD_LENGTH
                    + " and " + MAX_PASSWORD_LENGTH + " UTF-16 code units");
        }
    }
}
