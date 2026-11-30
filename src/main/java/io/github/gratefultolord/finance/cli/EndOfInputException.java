package io.github.gratefultolord.finance.cli;

public final class EndOfInputException extends RuntimeException {
    public EndOfInputException() {
        super("Ввод завершён");
    }
}
