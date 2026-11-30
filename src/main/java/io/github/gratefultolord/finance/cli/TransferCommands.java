package io.github.gratefultolord.finance.cli;

import java.math.BigDecimal;

import io.github.gratefultolord.finance.application.dto.TransferResult;
import io.github.gratefultolord.finance.application.exception.TransferException;
import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.TransferService;

import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatAmount;

final class TransferCommands {
    private final ConsoleIO io;
    private final ConsoleInput input;
    private final TransferService transfers;
    private final StatePersistence persistence;
    private final Runnable showNotifications;

    TransferCommands(ConsoleIO io, ConsoleInput input, TransferService transfers,
                     StatePersistence persistence, Runnable showNotifications) {
        this.io = io;
        this.input = input;
        this.transfers = transfers;
        this.persistence = persistence;
        this.showNotifications = showNotifications;
    }

    void run() {
        io.println("=== Перевод средств ===");
        String recipient = io.readLine("Получатель: ");
        BigDecimal amount = input.readPositiveAmount("Сумма: ");
        io.println("Получатель: " + recipient);
        io.println("Сумма перевода: " + formatAmount(amount));
        if (!input.readConfirmation("Подтвердить перевод? (да/нет): ")) {
            io.println("Перевод отменён.");
            return;
        }

        TransferResult result;
        try {
            result = transfers.transfer(recipient, amount);
        } catch (TransferException error) {
            io.println(switch (error.reason()) {
                case RECIPIENT_NOT_FOUND -> "Получатель не найден.";
                case INVALID_USERNAME -> "Некорректное имя получателя.";
                case SELF_TRANSFER -> "Перевод самому себе запрещён.";
                case INVALID_AMOUNT -> "Сумма перевода должна быть положительной.";
                case INSUFFICIENT_FUNDS -> "Недостаточно средств для перевода.";
                case STORAGE_LIMIT -> "Перевод превышает ограничения формата хранения.";
            });
            return;
        }

        persistence.save();
        io.println("Перевод выполнен.");
        io.println("Получатель: " + result.recipientUsername());
        io.println("Сумма: " + formatAmount(result.amount()));
        io.println("Ваш баланс: " + formatAmount(result.senderBalance()));
        showNotifications.run();
    }
}
