package ru.spbgut.filemanager;

import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;

/** Общие пользовательские сообщения для графического и консольного режимов. */
public final class OperationMessage {
    /** Экземпляр не требуется. */
    private OperationMessage() { }

    /**
     * Преобразует исключение файловой операции в короткое сообщение.
     * @param problem причина сбоя
     * @return сообщение для пользователя
     */
    public static String describe(Throwable problem) {
        if (problem.getSuppressed().length != 0) {
            return "Копирование прервано. Проверьте папку назначения: могла остаться неполная копия.";
        }
        if (problem instanceof FileAlreadyExistsException) {
            return "Файл с таким именем уже есть. Копирование отменено.";
        }
        if (problem instanceof NoSuchFileException) return "Файл или папка не найдены.";
        if (problem instanceof NotDirectoryException) return "Указанный путь не является папкой.";
        if (problem instanceof AccessDeniedException || problem instanceof SecurityException) {
            return "Нет доступа к файлу или папке.";
        }
        if (problem instanceof InvalidPathException) return "Проверьте введённый путь.";
        if (problem instanceof FileSystemException error && error.getReason() != null) {
            return error.getReason();
        }
        return "Не удалось выполнить файловую операцию.";
    }
}
