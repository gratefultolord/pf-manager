package io.github.gratefultolord.finance.cli;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.Objects;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class ConsoleIO {
    private final BufferedReader reader;
    private final Writer writer;
    private final Console console;
    private final boolean warnAboutEcho;

    public ConsoleIO(Reader reader, Writer writer) {
        this(Objects.requireNonNull(reader, "reader must not be null"), writer, null, false);
    }

    private ConsoleIO(Reader reader, Writer writer, Console console, boolean warnAboutEcho) {
        this.reader = console == null ? new BufferedReader(reader) : null;
        this.writer = Objects.requireNonNull(writer, "writer must not be null");
        this.console = console;
        this.warnAboutEcho = warnAboutEcho;
    }

    public static ConsoleIO system() {
        Console console = System.console();
        if (console != null) {
            return new ConsoleIO(null, console.writer(), console, false);
        }
        return new ConsoleIO(new InputStreamReader(System.in, UTF_8),
                new PrintWriter(System.out, false, UTF_8), null, true);
    }

    public String readLine(String prompt) {
        print(prompt);
        try {
            return requireInput(console == null ? reader.readLine() : console.readLine());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public char[] readPassword(String prompt) {
        if (console != null) {
            char[] password = console.readPassword("%s", prompt);
            checkOutput();
            return requireInput(password);
        }
        if (warnAboutEcho) {
            println("Внимание: ввод пароля может отображаться на экране.");
        }
        return readLine(prompt).toCharArray();
    }

    public void print(String message) {
        try {
            writer.write(message);
            writer.flush();
            checkOutput();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void println(String message) {
        print(message + System.lineSeparator());
    }

    public void println() {
        print(System.lineSeparator());
    }

    private void checkOutput() {
        if (writer instanceof PrintWriter printWriter && printWriter.checkError()) {
            throw new UncheckedIOException(new IOException("Не удалось записать данные в консоль"));
        }
    }

    private static <T> T requireInput(T value) {
        if (value == null) {
            throw new EndOfInputException();
        }
        return value;
    }
}
