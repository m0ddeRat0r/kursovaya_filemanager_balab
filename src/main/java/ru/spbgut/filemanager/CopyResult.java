package ru.spbgut.filemanager;

import java.nio.file.Path;

/**
 * Результат завершённого копирования.
 * @param target путь к новой копии
 * @param bytes число фактически записанных байтов
 */
public record CopyResult(Path target, long bytes) { }
