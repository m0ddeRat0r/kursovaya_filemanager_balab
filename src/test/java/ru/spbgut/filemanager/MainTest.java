package ru.spbgut.filemanager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MainTest {
    @TempDir Path temp;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    @Test
    void helpExplainsBothCommands() {
        assertEquals(0, run("--help"));
        assertTrue(output().contains("list <папка>"));
        assertTrue(output().contains("copy <файл>"));
    }

    @Test
    void listShowsSizeAndUnicodeName() throws IOException {
        Files.write(temp.resolve("Отчёт 8.txt"), new byte[23]);
        assertEquals(0, run("list", temp.toString()));
        assertTrue(output().contains("23\tФайл\tОтчёт 8.txt"));
    }

    @Test
    void copyDisplaysCount() throws IOException {
        Path src = Files.writeString(temp.resolve("one.txt"), "123");
        Path dir = Files.createDirectory(temp.resolve("dest"));
        assertEquals(0, run("copy", src.toString(), dir.toString()));
        assertTrue(output().contains("(3 байт)"));
        assertEquals("123", Files.readString(dir.resolve("one.txt")));
    }

    @Test
    void usageErrorHasSeparateStatus() {
        assertEquals(2, run("copy", "one.txt"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("Неверная команда"));
    }

    @Test
    void invalidPathHasSeparateStatus() {
        assertEquals(2, run("list", "bad\u0000path"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("путь"));
    }

    @Test
    void missingFolderReportsOperationError() {
        assertEquals(1, run("list", temp.resolve("missing").toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("не найдены"));
    }

    private int run(String... args) {
        try (PrintStream first = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream second = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            return Main.run(args, first, second);
        }
    }

    private String output() {
        return out.toString(StandardCharsets.UTF_8);
    }
}
