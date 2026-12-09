package ru.spbgut.filemanager;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Читает метаданные каталога и копирует отдельные файлы без замены. */
public final class FileService {
    /** Журнал файловых операций. */
    private static final Logger LOG = LogManager.getLogger(FileService.class);
    /** Папки первыми, затем сортировка по имени с однозначным разрешением равенства. */
    private static final Comparator<FileEntry> ORDER = Comparator
            .comparing((FileEntry entry) -> entry.kind() != EntryKind.DIRECTORY)
            .thenComparing(FileEntry::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(FileEntry::name);

    /** Создаёт сервис, не связанный с конкретным каталогом. */
    public FileService() { }

    /**
     * Читает только непосредственные записи каталога.
     * @param directory папка для просмотра
     * @return канонический путь и отсортированные снимки
     * @throws IOException если каталог нельзя открыть или дочитать
     */
    public DirectoryView browse(Path directory) throws IOException {
        Path real = resolveDirectory(directory);
        try (Stream<Path> paths = Files.list(real)) {
            List<FileEntry> entries = paths.map(this::readEntry).sorted(ORDER).toList();
            LOG.info("Открыта папка {}: {} записей", real, entries.size());
            return new DirectoryView(real, entries);
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
    }

    /**
     * Копирует обычный файл в другую существующую папку под тем же именем.
     * @param file обычный файл, не символьная ссылка
     * @param destination каталог назначения
     * @return путь и размер новой копии
     * @throws IOException если путь недоступен, выбран не файл, выбран исходный
     *         каталог, имя занято или копирование прервалось
     */
    public CopyResult copy(Path file, Path destination) throws IOException {
        Path source = file.toAbsolutePath().normalize();
        BasicFileAttributes attributes = Files.readAttributes(
                source, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile()) {
            throw new FileSystemException(source.toString(), null, "Нужен обычный файл.");
        }
        Path dir = resolveDirectory(destination);
        if (Files.isSameFile(source.getParent(), dir)) {
            throw new FileSystemException(source.toString(), dir.toString(), "Выберите другую папку.");
        }
        Path target = dir.resolve(source.getFileName());
        long bytes = writeCopy(source, target);
        LOG.info("Скопирован {} в {} ({} байт)", source, target, bytes);
        return new CopyResult(target, bytes);
    }

    /**
     * Проверяет тип каталога и приводит путь к реальному расположению.
     * @param path путь от пользователя
     * @return канонический путь папки
     * @throws IOException если путь отсутствует или не является папкой
     */
    private Path resolveDirectory(Path path) throws IOException {
        Path real = path.toRealPath();
        if (!Files.isDirectory(real)) {
            throw new NotDirectoryException(real.toString());
        }
        return real;
    }

    /**
     * Читает вид и логический размер записи, не переходя по символической ссылке.
     * @param path запись в каталоге
     * @return снимок, в том числе недоступная запись при ошибке атрибутов
     */
    private FileEntry readEntry(Path path) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(
                    path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            EntryKind type = kindOf(attributes);
            return new FileEntry(path, type, type == EntryKind.FILE ? attributes.size() : -1);
        } catch (IOException | SecurityException exception) {
            LOG.warn("Не удалось прочитать атрибуты {}: {}", path, exception.toString());
            return new FileEntry(path, EntryKind.UNAVAILABLE, -1);
        }
    }

    /**
     * Преобразует атрибуты ОС в вид записи.
     * @param attributes полученные метаданные
     * @return вид записи для модели
     */
    private EntryKind kindOf(BasicFileAttributes attributes) {
        if (attributes.isDirectory()) return EntryKind.DIRECTORY;
        if (attributes.isRegularFile()) return EntryKind.FILE;
        if (attributes.isSymbolicLink()) return EntryKind.LINK;
        return EntryKind.OTHER;
    }

    /**
     * Открывает только новый файл и передаёт поток байтов.
     * @param source путь источника
     * @param target имя новой копии
     * @return число переданных байтов
     * @throws IOException если открыть, записать или закрыть потоки не удалось
     */
    private long writeCopy(Path source, Path target) throws IOException {
        boolean created = false;
        try (InputStream input = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
            try (OutputStream output = Files.newOutputStream(target,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                created = true;
                return input.transferTo(output);
            }
        } catch (IOException | SecurityException exception) {
            if (created) removePartial(target, exception);
            throw exception;
        }
    }

    /**
     * Удаляет незавершённую копию после ошибки записи.
     * @param target созданный этой операцией файл
     * @param failure исходная ошибка, к которой добавляется ошибка удаления
     */
    private void removePartial(Path target, Exception failure) {
        try {
            Files.deleteIfExists(target);
        } catch (IOException | SecurityException cleanup) {
            failure.addSuppressed(cleanup);
            LOG.warn("Осталась неполная копия {}: {}", target, cleanup.toString());
        }
    }
}
