package ru.spbgut.filemanager.ui;

import javafx.application.Application;
import javafx.stage.Stage;
import ru.spbgut.filemanager.FileService;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Точка входа графического режима. */
public final class FileManagerApp extends Application {
    /** Публичный конструктор для JavaFX. */
    public FileManagerApp() { }

    /**
     * Запускает начальное окно приложения.
     * @param args необязательный путь начальной папки
     */
    public static void open(String[] args) {
        launch(FileManagerApp.class, args);
    }

    /**
     * Создаёт окно и загружает начальный каталог.
     * @param stage основная сцена окна
     */
    @Override
    public void start(Stage stage) {
        ManagerWindow window = new ManagerWindow(stage, new FileService(), ManagerWindow::pickFolder);
        window.show(initialFolder());
    }

    /**
     * Выбирает каталог из аргумента, а при его отсутствии — домашнюю папку.
     * @return путь первой отображаемой папки
     */
    private Path initialFolder() {
        if (!getParameters().getRaw().isEmpty()) {
            try {
                return Path.of(getParameters().getRaw().get(0));
            } catch (InvalidPathException ignored) {
                return Path.of(System.getProperty("user.home"));
            }
        }
        return Path.of(System.getProperty("user.home"));
    }
}
