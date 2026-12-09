package ru.spbgut.filemanager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FileServiceTest {
    @TempDir Path temp;
    private final FileService service = new FileService();

    @Test
    void showsFoldersFirstAndExactSizesWithoutRecursion() throws IOException {
        Path child = Files.createDirectory(temp.resolve("Вложенная папка"));
        Files.writeString(child.resolve("скрыт от текущей таблицы.txt"), "test");
        Files.createFile(temp.resolve("b.txt"));
        Files.write(temp.resolve("A.bin"), new byte[]{1, 2, 3});

        DirectoryView view = service.browse(temp);
        assertEquals(temp.toRealPath(), view.directory());
        assertEquals(List.of("Вложенная папка", "A.bin", "b.txt"),
                view.entries().stream().map(FileEntry::name).toList());
        assertEquals(List.of(-1L, 3L, 0L), view.entries().stream().map(FileEntry::sizeBytes).toList());
        assertEquals(List.of("—", "3", "0"), view.entries().stream().map(FileEntry::sizeLabel).toList());
        assertThrows(UnsupportedOperationException.class, () -> view.entries().clear());
    }

    @Test
    void emptyFolderHasNoRows() throws IOException {
        assertTrue(service.browse(temp).entries().isEmpty());
    }

    @Test
    void directoryForBrowseMustExist() {
        assertThrows(NoSuchFileException.class, () -> service.browse(temp.resolve("отсутствует")));
    }

    @Test
    void cannotBrowseAFile() throws IOException {
        Path file = Files.createFile(temp.resolve("пустой файл"));
        assertThrows(NotDirectoryException.class, () -> service.browse(file));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2048, 2_097_152})
    void copiesBytesAndKeepsSource(int size) throws IOException {
        byte[] content = new byte[size];
        new Random(8L).nextBytes(content);
        Path source = Files.write(temp.resolve("Проверка  файл.bin"), content);
        Path dest = Files.createDirectory(temp.resolve("Копии"));
        CopyResult result = service.copy(source, dest);

        assertEquals(dest.toRealPath().resolve(source.getFileName()), result.target());
        assertEquals(size, result.bytes());
        assertEquals(-1L, Files.mismatch(source, result.target()));
        assertArrayEquals(content, Files.readAllBytes(result.target()));
        assertEquals(size, Files.size(source));
    }

    @Test
    void existingTargetFileIsNotOverwritten() throws IOException {
        Path source = Files.writeString(temp.resolve("notes.txt"), "source");
        Path dir = Files.createDirectory(temp.resolve("copies"));
        Path existing = Files.writeString(dir.resolve("notes.txt"), "existing");
        assertThrows(FileAlreadyExistsException.class, () -> service.copy(source, dir));
        assertEquals("existing", Files.readString(existing));
        assertEquals("source", Files.readString(source));
    }

    @Test
    void existingTargetDirectoryIsNotOverwritten() throws IOException {
        Path source = Files.writeString(temp.resolve("same.txt"), "data");
        Path dir = Files.createDirectory(temp.resolve("copies"));
        Path existing = Files.createDirectory(dir.resolve("same.txt"));
        assertThrows(FileAlreadyExistsException.class, () -> service.copy(source, dir));
        assertTrue(Files.isDirectory(existing));
    }

    @Test
    void canonicalSourceFolderIsRejected() throws IOException {
        Path source = Files.writeString(temp.resolve("same.txt"), "abc");
        Path child = Files.createDirectory(temp.resolve("child"));
        FileSystemException error = assertThrows(FileSystemException.class,
                () -> service.copy(source, child.resolve("..")));
        assertEquals("Выберите другую папку.", error.getReason());
        assertEquals("abc", Files.readString(source));
    }

    @Test
    void missingCopySourceFailsWithoutCreatingDestinationFile() {
        Path missing = temp.resolve("none.txt");
        assertThrows(NoSuchFileException.class, () -> service.copy(missing, temp));
        assertFalse(Files.exists(missing));
    }

    @Test
    void missingDestinationDoesNotGetCreated() throws IOException {
        Path source = Files.createFile(temp.resolve("file.txt"));
        Path missing = temp.resolve("not-there");
        assertThrows(NoSuchFileException.class, () -> service.copy(source, missing));
        assertFalse(Files.exists(missing));
    }

    @Test
    void destinationMustBeDirectory() throws IOException {
        Path source = Files.createFile(temp.resolve("file.txt"));
        Path destination = Files.createFile(temp.resolve("destination.txt"));
        assertThrows(NotDirectoryException.class, () -> service.copy(source, destination));
        assertEquals(0, Files.size(destination));
    }

    @Test
    void doesNotCopyDirectories() throws IOException {
        Path source = Files.createDirectory(temp.resolve("source-dir"));
        Path dest = Files.createDirectory(temp.resolve("copies"));
        assertThrows(FileSystemException.class, () -> service.copy(source, dest));
        assertFalse(Files.exists(dest.resolve("source-dir")));
    }

    @Test
    void doesNotFollowSymbolicLinksInListingOrCopy() throws IOException {
        Path source = Files.writeString(temp.resolve("a.txt"), "content");
        Path link = temp.resolve("link.txt");
        try {
            Files.createSymbolicLink(link, source.getFileName());
        } catch (IOException | UnsupportedOperationException exception) {
            assumeTrue(false, "Символьные ссылки недоступны на этом стенде: " + exception);
        }
        Path dest = Files.createDirectory(temp.resolve("dest"));
        FileEntry row = service.browse(temp).entries().stream()
                .filter(entry -> entry.name().equals("link.txt")).findFirst().orElseThrow();
        assertEquals(EntryKind.LINK, row.kind());
        assertEquals(-1L, row.sizeBytes());
        assertThrows(FileSystemException.class, () -> service.copy(link, dest));
        assertFalse(Files.exists(dest.resolve("link.txt")));
    }
}
