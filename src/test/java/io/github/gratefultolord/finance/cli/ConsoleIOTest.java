package io.github.gratefultolord.finance.cli;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ConsoleIOTest {
    @Test
    void shouldRejectNullStreams() {
        assertThrows(NullPointerException.class, () -> new ConsoleIO(null, new StringWriter()));
        assertThrows(NullPointerException.class, () -> new ConsoleIO(new StringReader(""), null));
    }

    @Test
    void shouldReadConsecutiveLinesWithoutTrimmingOrSkippingEmptyLines() {
        ConsoleIO io = new ConsoleIO(new StringReader("  текст  \r\n\nпоследняя"), new StringWriter());

        assertEquals("  текст  ", io.readLine(""));
        assertEquals("", io.readLine(""));
        assertEquals("последняя", io.readLine(""));
        assertThrows(EndOfInputException.class, () -> io.readLine(""));
    }

    @Test
    void shouldFlushPromptBeforeReading() {
        AtomicBoolean flushed = new AtomicBoolean();
        StringWriter output = new StringWriter() {
            @Override
            public void flush() {
                flushed.set(true);
            }
        };
        StringReader input = new StringReader("ответ\n") {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                assertEquals("Вопрос? ", output.toString());
                assertTrue(flushed.get());
                return super.read(buffer, offset, length);
            }
        };

        assertEquals("ответ", new ConsoleIO(input, output).readLine("Вопрос? "));
    }

    @Test
    void shouldSignalEofForEmptyStreamAndWhenReadingPassword() {
        ConsoleIO io = new ConsoleIO(new StringReader(""), new StringWriter());

        assertThrows(EndOfInputException.class, () -> io.readLine(""));
        assertThrows(EndOfInputException.class, () -> io.readPassword(""));
    }

    @Test
    void shouldReadPasswordWithoutWritingIt() {
        StringWriter output = new StringWriter();
        ConsoleIO io = new ConsoleIO(new StringReader(" пароль \nобычная строка"), output);

        assertArrayEquals(" пароль ".toCharArray(), io.readPassword("Пароль: "));
        assertEquals("Пароль: ", output.toString());
        assertEquals("обычная строка", io.readLine(""));
    }

    @Test
    void shouldPrintWithAndWithoutLineSeparators() {
        StringWriter output = new StringWriter();
        ConsoleIO io = new ConsoleIO(new StringReader(""), output);

        io.print("первая");
        io.println(" строка");
        io.println();

        assertEquals("первая строка" + System.lineSeparator().repeat(2), output.toString());
    }

    @Test
    void shouldPropagateReadFailureInsteadOfEof() {
        IOException failure = new IOException("read failed");
        StringReader input = new StringReader("") {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw failure;
            }
        };
        ConsoleIO io = new ConsoleIO(input, new StringWriter());

        assertSame(failure, assertThrows(UncheckedIOException.class, () -> io.readLine("")).getCause());
        assertSame(failure, assertThrows(UncheckedIOException.class, () -> io.readPassword("")).getCause());
    }

    @Test
    void shouldPropagateWriteFailureEvenThroughPrintWriter() {
        IOException failure = new IOException("write failed");
        Writer output = new Writer() {
            @Override
            public void write(char[] buffer, int offset, int length) throws IOException {
                throw failure;
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };

        ConsoleIO direct = new ConsoleIO(new StringReader(""), output);
        ConsoleIO wrapped = new ConsoleIO(new StringReader(""), new PrintWriter(output));
        assertSame(failure, assertThrows(UncheckedIOException.class, () -> direct.print("вывод")).getCause());
        assertThrows(UncheckedIOException.class, () -> wrapped.println("вывод"));
    }

    @Test
    void shouldPropagatePromptFlushFailureBeforeReading() {
        IOException failure = new IOException("flush failed");
        Writer output = new Writer() {
            @Override
            public void write(char[] buffer, int offset, int length) {
            }

            @Override
            public void flush() throws IOException {
                throw failure;
            }

            @Override
            public void close() {
            }
        };
        StringReader input = new StringReader("") {
            @Override
            public int read(char[] buffer, int offset, int length) {
                return fail("Input read before the prompt was flushed");
            }
        };

        ConsoleIO io = new ConsoleIO(input, output);
        assertSame(failure, assertThrows(UncheckedIOException.class, () -> io.readLine("Ввод: ")).getCause());
    }

    @Test
    void shouldLeaveInjectedStreamsOpenAfterEof() {
        StringReader input = new StringReader("текст\n") {
            @Override
            public void close() {
                fail("Reader closed");
            }
        };
        StringWriter output = new StringWriter() {
            @Override
            public void close() {
                fail("Writer closed");
            }
        };
        ConsoleIO io = new ConsoleIO(input, output);

        assertEquals("текст", io.readLine(""));
        assertThrows(EndOfInputException.class, () -> io.readLine(""));
        io.println("готово");
        assertEquals("готово" + System.lineSeparator(), output.toString());
    }
}
