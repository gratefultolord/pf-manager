package io.github.gratefultolord.finance.cli;

import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.model.TransactionType;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleInputTest {
    private static final String PROMPT = "Ввод> ";
    private final StringWriter output = new StringWriter();

    @Test
    void shouldStripAndRetryBlankText() {
        assertEquals("Новая категория", input("\n \t\u2003\n\u2003Новая категория ").readNonBlank(PROMPT));
        assertRetries(2, "Ввод не должен быть пустым.");
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, Integer.MAX_VALUE})
    void shouldReadIntegersIncludingBounds(int expected) {
        assertEquals(expected, input(" " + expected).readInt(PROMPT, Integer.MIN_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void shouldRetryIntegersOutsideRangeOrWithInvalidSyntax() {
        String lines = "2147483648\n-2147483649\n-1\n3\n1.0\ntext\n2";
        assertEquals(2, input(lines).readInt(PROMPT, 0, 2));
        assertRetries(6, "Введите целое число от 0 до 2.");
    }

    @Test
    void shouldCheckRangeBeforeReadingAndAllowEqualBounds() {
        ConsoleInput reader = input("5");
        assertThrows(IllegalArgumentException.class, () -> reader.readInt(PROMPT, 6, 5));
        assertEquals("", output.toString());
        assertEquals(5, reader.readInt(PROMPT, 5, 5));
    }

    @ParameterizedTest
    @CsvSource(value = {"42|42", "1.25|1.25", " 12,300 |12.300", "+,5|0.5",
            "0.0000000000000000000000000001|0.0000000000000000000000000001"}, delimiter = '|')
    void shouldReadExactPositiveDecimal(String value, String expected) {
        assertEquals(new BigDecimal(expected), input(value).readPositiveAmount(PROMPT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "0", "0,00", "NaN", "Infinity", "1e2", "1E-2",
            "1,234.50", "1.2.3", "1,2,3", "12 000", "1,", ".", "abc"})
    void shouldRetryInvalidAmount(String value) {
        assertEquals(new BigDecimal("2.50"), input(value + "\n2,50").readPositiveAmount(PROMPT));
        assertRetries(1, "Введите положительную сумму");
    }

    @Test
    void shouldReadEmptyDateAndRetryInvalidDates() {
        ConsoleInput reader = input(" \t\n2023-02-29\n2024-04-31\n2024-2-29\n29.02.2024\n 2024-02-29 ");
        assertEquals(Optional.empty(), reader.readOptionalDate(""));
        assertEquals(Optional.of(LocalDate.of(2024, 2, 29)), reader.readOptionalDate(PROMPT));
        assertRetries(4, "Введите существующую дату");
    }

    @Test
    void shouldReadEveryTransactionTypeOptionAndRetryInvalidValues() {
        ConsoleInput reader = input("\n 0 \n3\nДоход\n1\n2");
        assertEquals(Optional.empty(), reader.readOptionalTransactionType(""));
        assertEquals(Optional.empty(), reader.readOptionalTransactionType(""));
        assertEquals(Optional.of(TransactionType.INCOME), reader.readOptionalTransactionType(PROMPT));
        assertRetries(2, "Введите 0 (все операции)");
        assertEquals(Optional.of(TransactionType.EXPENSE), reader.readOptionalTransactionType(""));
    }

    @Test
    void shouldReadEmptyAndUnmodifiableCategorySetsPreservingCase() {
        ConsoleInput reader = input("\n Еда ,\u2003Транспорт, Еда, еда ");
        assertEquals(Set.of(), reader.readCategoryNames(""));
        Set<String> names = reader.readCategoryNames(PROMPT);
        assertEquals(Set.of("Еда", "Транспорт", "еда"), names);
        assertThrows(UnsupportedOperationException.class, () -> names.add("Связь"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Еда,", ",Еда", "Еда,,Транспорт", "Еда, \u2003 ,Транспорт", ","})
    void shouldRetryCategoryListsWithEmptyElements(String value) {
        assertEquals(Set.of("Еда", "Связь"), input(value + "\nЕда, Связь").readCategoryNames(PROMPT));
        assertRetries(1, "Введите названия категорий");
    }

    @ParameterizedTest
    @CsvSource({"ДА,true", "Д,true", "YeS,true", "Y,true", "НЕТ,false", "Н,false", "No,false", "N,false"})
    void shouldReadConfirmationIgnoringCaseAndPadding(String value, boolean expected) {
        assertEquals(expected, input(" " + value + " ").readConfirmation(PROMPT));
    }

    @Test
    void shouldRetryUnknownConfirmation() {
        assertFalse(input("возможно\n\nнет").readConfirmation(PROMPT));
        assertRetries(2, "Введите «да» или «нет».");
    }

    @Test
    void shouldPropagateEofFromEveryReadingMethodAfterValidationFailure() {
        assertAll(
                () -> assertThrows(EndOfInputException.class, () -> input("\n").readNonBlank("")),
                () -> assertThrows(EndOfInputException.class, () -> input("x\n").readInt("", 0, 1)),
                () -> assertThrows(EndOfInputException.class, () -> input("0\n").readPositiveAmount("")),
                () -> assertThrows(EndOfInputException.class, () -> input("x\n").readOptionalDate("")),
                () -> assertThrows(EndOfInputException.class, () -> input("4\n").readOptionalTransactionType("")),
                () -> assertThrows(EndOfInputException.class, () -> input("Еда,\n").readCategoryNames("")),
                () -> assertThrows(EndOfInputException.class, () -> input("x\n").readConfirmation("")));
    }

    @Test
    void shouldRejectNullConsoleIo() {
        assertThrows(NullPointerException.class, () -> new ConsoleInput(null));
    }

    private ConsoleInput input(String lines) {
        return new ConsoleInput(new ConsoleIO(new StringReader(lines), output));
    }

    private void assertRetries(int retries, String error) {
        String response = output.toString();
        assertEquals(retries + 1, response.split(PROMPT, -1).length - 1);
        assertTrue(response.contains(error));
    }
}
