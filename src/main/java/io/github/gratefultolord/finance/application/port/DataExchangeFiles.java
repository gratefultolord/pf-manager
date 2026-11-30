package io.github.gratefultolord.finance.application.port;

import java.nio.file.Path;

import io.github.gratefultolord.finance.application.dto.FinancialReport;
import io.github.gratefultolord.finance.core.model.Wallet;

/** User-selected exchange files. Implementations report expected file errors with DataExchangeException. */
public interface DataExchangeFiles {
    enum Format { JSON, CSV }

    Wallet readWallet(Path file, Format format);

    void validateStorable(Wallet wallet, Path source);

    boolean outputExists(Path file);

    void writeWallet(Path file, Format format, Wallet wallet, boolean replace);

    void writeReport(Path file, FinancialReport report, boolean replace);
}
