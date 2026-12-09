package ru.spbgut.filemanager;

import java.nio.file.Path;

/**
 * Снимок одной записи каталога.
 * @param path путь к записи
 * @param kind вид записи
 * @param sizeBytes размер обычного файла в байтах; для остальных объектов −1
 */
public record FileEntry(Path path, EntryKind kind, long sizeBytes) {
    /**
     * Возвращает имя без родительского пути.
     * @return имя файла или папки
     */
    public String name() {
        return path.getFileName().toString();
    }

    /**
     * Отображает размер обычного файла либо прочерк.
     * @return десятичная запись размера или прочерк
     */
    public String sizeLabel() {
        return sizeBytes >= 0 ? Long.toString(sizeBytes) : "—";
    }
}
