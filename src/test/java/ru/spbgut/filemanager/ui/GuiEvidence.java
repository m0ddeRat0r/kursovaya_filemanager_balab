package ru.spbgut.filemanager.ui;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import ru.spbgut.filemanager.FileEntry;
import ru.spbgut.filemanager.FileService;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Сценарий проверки реального окна с фиксированным выбором папки. */
public final class GuiEvidence {
    private static Scene scene;
    private static Stage stage;

    private GuiEvidence() { }

    public static void main(String[] args) throws Exception {
        Path evidence = Files.createDirectories(Path.of(args[0])).toAbsolutePath();
        Path demo = Files.createTempDirectory(evidence, "demo-");
        Path input = Files.createDirectory(demo.resolve("Исходная папка"));
        Path target = Files.createDirectory(demo.resolve("Копии"));
        Files.createDirectory(input.resolve("Архив"));
        Files.write(input.resolve("данные.bin"), new byte[2048]);
        Files.createFile(input.resolve("пустой.txt"));
        Files.writeString(input.resolve("заметки.txt"), "Вариант 8\n");

        Platform.startup(() -> { });
        try {
            startWindow(input, target);
            await(() -> status().startsWith("Папка открыта"));
            check(fx(() -> table().getItems().size()) == 4, "Число строк");
            check(fx(() -> table().getItems().get(1).sizeBytes()) == 2048, "Размер файла");
            fx(() -> table().getSelectionModel().select(1));
            screenshot(evidence.resolve("01-list.png"));
            System.out.println("G1 OK: 4 строки, данные.bin — 2048 байт");

            fx(() -> button("copy").fire());
            await(() -> status().startsWith("Скопировано 2048 байт"));
            check(Files.mismatch(input.resolve("данные.bin"), target.resolve("данные.bin")) == -1L,
                    "Содержимое копии");
            screenshot(evidence.resolve("02-copy.png"));
            System.out.println("G2 OK: окно скопировало файл, байты совпали");

            fx(() -> button("copy").fire());
            await(() -> status().startsWith("Файл с таким именем уже есть"));
            check(Files.mismatch(input.resolve("данные.bin"), target.resolve("данные.bin")) == -1L,
                    "Существующая копия не изменена");
            screenshot(evidence.resolve("03-conflict.png"));
            System.out.println("G3 OK: окно отказало в перезаписи");

            fx(() -> {
                table().getSelectionModel().select(0);
                button("copy").fire();
            });
            await(() -> status().startsWith("Выберите обычный файл"));
            screenshot(evidence.resolve("04-folder-error.png"));
            System.out.println("G4 OK: окно отклонило папку как источник");

            fx(() -> {
                TextField address = (TextField) scene.lookup("#directory");
                address.setText(demo.resolve("Нет такой папки").toString());
                button("open").fire();
            });
            await(() -> status().startsWith("Файл или папка не найдены"));
            check(fx(() -> table().getItems().size()) == 4, "Таблица не изменилась");
            System.out.println("G5 OK: ошибочный путь, прежняя папка сохранена");
        } finally {
            Platform.exit();
        }
    }

    private static void startWindow(Path input, Path target) throws Exception {
        fx(() -> {
            stage = new Stage();
            ManagerWindow window = new ManagerWindow(stage, new FileService(),
                    (owner, initial, title) -> Optional.of(target));
            window.show(input);
            scene = stage.getScene();
        });
    }

    @SuppressWarnings("unchecked")
    private static TableView<FileEntry> table() {
        return (TableView<FileEntry>) scene.lookup("#files");
    }

    private static Button button(String id) {
        return (Button) scene.lookup("#" + id);
    }

    private static String status() {
        return ((Label) scene.lookup("#status")).getText();
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long start = System.nanoTime();
        while (Duration.ofNanos(System.nanoTime() - start).toSeconds() < 7L) {
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(25L);
        }
        throw new AssertionError("Ожидался другой статус: " + fx(GuiEvidence::status));
    }

    private static void screenshot(Path output) throws Exception {
        BufferedImage image = fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            WritableImage snapshot = scene.snapshot(null);
            int width = (int) snapshot.getWidth();
            int height = (int) snapshot.getHeight();
            int[] pixels = new int[width * height];
            snapshot.getPixelReader().getPixels(0, 0, width, height,
                    PixelFormat.getIntArgbInstance(), pixels, 0, width);
            BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            result.setRGB(0, 0, width, height, pixels, 0, width);
            return result;
        });
        check(ImageIO.write(image, "png", output.toFile()), "PNG");
    }

    private static void fx(Runnable action) throws Exception {
        fx(() -> {
            action.run();
            return null;
        });
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void check(boolean result, String assertion) {
        if (!result) throw new AssertionError(assertion);
    }
}
