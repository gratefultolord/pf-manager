package io.github.gratefultolord.finance.application.session;

import java.util.Objects;
import java.util.Optional;

import io.github.gratefultolord.finance.core.model.User;

public final class UserSession {
    private User currentUser;

    public void start(User user) {
        Objects.requireNonNull(user, "user must not be null");
        if (isAuthenticated()) {
            throw new IllegalStateException("A user session is already active");
        }
        currentUser = user;
    }

    public void clear() {
        currentUser = null;
    }

    public boolean isAuthenticated() {
        return currentUser != null;
    }

    public Optional<User> getCurrentUser() {
        return Optional.ofNullable(currentUser);
    }

    public User requireCurrentUser() {
        return getCurrentUser().orElseThrow(() -> new IllegalStateException("No active user session"));
    }
}
