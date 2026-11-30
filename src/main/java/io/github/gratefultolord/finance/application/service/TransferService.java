package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

import io.github.gratefultolord.finance.application.dto.TransferResult;
import io.github.gratefultolord.finance.application.exception.TransferException;
import io.github.gratefultolord.finance.application.exception.TransferException.Reason;
import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;

public final class TransferService {
    private static final String OUTGOING = "Исходящие переводы";
    private static final String INCOMING = "Входящие переводы";

    private final UserSession session;
    private final UserRepository repository;
    private final WalletStorageValidator storageValidator;

    public TransferService(UserSession session, UserRepository repository, WalletStorageValidator storageValidator) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.storageValidator = Objects.requireNonNull(storageValidator, "storageValidator must not be null");
    }

    /** Applies both wallet changes in memory. The caller coordinates durable publication. */
    public TransferResult transfer(String recipientUsername, BigDecimal amount) {
        User sender = session.requireCurrentUser();
        User recipient = repository.findByUsername(normalizeRecipient(recipientUsername))
                .orElseThrow(() -> new TransferException(Reason.RECIPIENT_NOT_FOUND));
        if (sender.getId().equals(recipient.getId())) {
            throw new TransferException(Reason.SELF_TRANSFER);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new TransferException(Reason.INVALID_AMOUNT);
        }

        Wallet senderWallet = sender.getWallet();
        Wallet recipientWallet = recipient.getWallet();
        if (senderWallet.getBalance().compareTo(amount) < 0) {
            throw new TransferException(Reason.INSUFFICIENT_FUNDS);
        }

        Wallet preparedSender = copyOf(senderWallet);
        Wallet preparedRecipient = copyOf(recipientWallet);
        Category outgoing = transferCategory(preparedSender, OUTGOING, TransactionType.EXPENSE);
        Category incoming = transferCategory(preparedRecipient, INCOMING, TransactionType.INCOME);
        LocalDateTime createdAt = LocalDateTime.now();
        UUID outgoingId = UUID.randomUUID();
        UUID incomingId;
        do {
            incomingId = UUID.randomUUID();
        } while (incomingId.equals(outgoingId));
        preparedSender.addTransaction(new Transaction(outgoingId, amount, outgoing.getType(), outgoing.getId(), createdAt));
        preparedRecipient.addTransaction(new Transaction(incomingId, amount, incoming.getType(), incoming.getId(), createdAt));
        validateStorable(preparedSender, preparedRecipient);

        TransferResult result = new TransferResult(sender.getUsername(), recipient.getUsername(), amount,
                outgoingId, incomingId, createdAt, preparedSender.getBalance());
        Wallet.replaceBothContents(senderWallet, preparedSender, recipientWallet, preparedRecipient);
        return result;
    }

    private static String normalizeRecipient(String username) {
        if (username == null) {
            throw new TransferException(Reason.INVALID_USERNAME);
        }
        try {
            return User.normalizeUsername(username);
        } catch (IllegalArgumentException error) {
            throw new TransferException(Reason.INVALID_USERNAME);
        }
    }

    private static Wallet copyOf(Wallet wallet) {
        Wallet copy = new Wallet(wallet.getId());
        copy.replaceContentsFrom(wallet);
        return copy;
    }

    private static Category transferCategory(Wallet wallet, String baseName, TransactionType type) {
        var occupied = new TreeMap<Integer, Category>();
        for (Category category : wallet.getCategories().values()) {
            int number = categoryNumber(baseName, category.getName());
            if (number > 0) {
                occupied.put(number, category);
            }
        }
        int free = 1;
        for (var entry : occupied.entrySet()) {
            if (entry.getValue().getType() == type) {
                return entry.getValue();
            }
            if (entry.getKey() == free) {
                free++;
            }
        }
        return wallet.createCategory(free == 1 ? baseName : baseName + " (" + free + ")", type);
    }

    private static int categoryNumber(String baseName, String name) {
        if (name.equalsIgnoreCase(baseName)) {
            return 1;
        }
        String prefix = baseName + " (";
        if (!name.regionMatches(true, 0, prefix, 0, prefix.length()) || !name.endsWith(")")) {
            return 0;
        }
        String suffix = name.substring(prefix.length(), name.length() - 1);
        try {
            int number = Integer.parseInt(suffix);
            return number >= 2 && suffix.equals(Integer.toString(number)) ? number : 0;
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private void validateStorable(Wallet sender, Wallet recipient) {
        try {
            storageValidator.validate(sender);
            storageValidator.validate(recipient);
        } catch (StorageException error) {
            throw new TransferException(Reason.STORAGE_LIMIT);
        }
    }
}
