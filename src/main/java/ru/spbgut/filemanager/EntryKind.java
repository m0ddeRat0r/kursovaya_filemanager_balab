package ru.spbgut.filemanager;

/** Вид записи в папке; только обычный файл можно копировать. */
public enum EntryKind {
    /** Обычный файл. */
    FILE("Файл"),
    /** Папка. */
    DIRECTORY("Папка"),
    /** Символьная ссылка. */
    LINK("Ссылка"),
    /** Другой тип объекта файловой системы. */
    OTHER("Другое"),
    /** Запись, атрибуты которой прочитать не удалось. */
    UNAVAILABLE("Недоступно");

    /** Подпись в таблице и консоли. */
    private final String label;

    /**
     * Сохраняет подпись вида объекта.
     * @param label подпись для пользователя
     */
    EntryKind(String label) {
        this.label = label;
    }

    /**
     * Возвращает название вида объекта.
     * @return подпись на русском языке
     */
    public String label() {
        return label;
    }
}
