package ru.spbgut.filemanager;

import java.nio.file.Path;
import java.util.List;

/**
 * Прочитанный каталог с упорядоченным списком непосредственных записей.
 * @param directory канонический путь открытой папки
 * @param entries список снимков записей
 */
public record DirectoryView(Path directory, List<FileEntry> entries) {
    /**
     * Создаёт представление каталога и защищает список от внешних изменений.
     * @param directory открытая папка
     * @param entries прочитанные записи
     */
    public DirectoryView {
        entries = List.copyOf(entries);
    }
}
