package io.github.gratefultolord.finance.infrastructure.repository;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.repository.UserRepository;

public final class InMemoryUserRepository implements UserRepository {
    private final Map<UUID, User> usersById = new HashMap<>();
    private final Map<String, UUID> userIdsByUsername = new HashMap<>();
    private final Set<UUID> walletIds = new HashSet<>();

    @Override
    public void save(User user) {
        Objects.requireNonNull(user, "user must not be null");
        UUID userId = user.getId();
        String username = user.getUsername();
        UUID walletId = user.getWallet().getId();

        if (usersById.containsKey(userId)) {
            throw new IllegalArgumentException("user id already exists: " + userId);
        }
        if (userIdsByUsername.containsKey(username)) {
            throw new IllegalArgumentException("username already exists: " + username);
        }
        if (walletIds.contains(walletId)) {
            throw new IllegalArgumentException("wallet already belongs to another user: " + walletId);
        }

        usersById.put(userId, user);
        userIdsByUsername.put(username, userId);
        walletIds.add(walletId);
    }

    @Override
    public Optional<User> findById(UUID id) {
        Objects.requireNonNull(id, "id must not be null");
        return Optional.ofNullable(usersById.get(id));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        UUID userId = userIdsByUsername.get(User.normalizeUsername(username));
        return Optional.ofNullable(userId).map(usersById::get);
    }

    @Override
    public List<User> findAll() {
        return usersById.values().stream().sorted(Comparator.comparing(User::getUsername)).toList();
    }
}
