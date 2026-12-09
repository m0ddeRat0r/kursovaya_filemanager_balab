package ru.spbgut.filemanager.ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filemanager.CopyResult;
import ru.spbgut.filemanager.DirectoryView;
import ru.spbgut.filemanager.EntryKind;
import ru.spbgut.filemanager.FileEntry;
import ru.spbgut.filemanager.FileService;
import ru.spbgut.filemanager.OperationMessage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;

/** Окно каталога, не выполняющее чтение и копирование в потоке интерфейса. */
final class ManagerWindow {
    /** Журнал неуспешных действий в окне. */
    private static final Logger LOG = LogManager.getLogger(ManagerWindow.class);

    /** Определяет способ выбора папки; в обычном режиме открывается DirectoryChooser. */
    @FunctionalInterface
    interface FolderPicker {
        /**
         * Предлагает выбрать каталог.
         * @param owner родительское окно
         * @param initial текущий каталог
         * @param title заголовок диалога
         * @return выбранная папка либо пустой результат при отмене
         */
        Optional<Path> choose(Stage owner, Path initial, String title);
    }

    /** Родительское окно элементов управления. */
    private final Stage stage;
    /** Сервис просмотра и копирования. */
    private final FileService service;
    /** Диалог выбора каталога. */
    private final FolderPicker folderPicker;
    /** Признак незавершённой фоновой операции. */
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    /** Поле пути для навигации. */
    private final TextField address = new TextField();
    /** Список записей открытой папки. */
    private final TableView<FileEntry> table = new TableView<>();
    /** Строка с числом записей и файлов. */
    private final Label count = new Label("Папка не открыта");
    /** Результат последней операции или ошибка. */
    private final Label status = new Label("Выберите папку");
    /** Последний успешно прочитанный каталог. */
    private Path current;

    /**
     * Создаёт представление и подключает его к файловому сервису.
     * @param stage окно JavaFX
     * @param service файловые операции
     * @param picker способ выбора каталога
     */
    ManagerWindow(Stage stage, FileService service, FolderPicker picker) {
        this.stage = stage;
        this.service = service;
        this.folderPicker = picker;
    }

    /**
     * Показывает окно и запрашивает содержимое начальной папки.
     * @param directory каталог для первой загрузки
     */
    void show(Path directory) {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("shell");
        root.setTop(createHeader());
        root.setCenter(createTable());
        root.setBottom(createFooter());
        Scene scene = new Scene(root, 930, 580);
        scene.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/window.css")).toExternalForm());
        stage.setTitle("Файловый менеджер");
        stage.setScene(scene);
        stage.setMinWidth(720);
        stage.setMinHeight(425);
        stage.show();
        openDirectory(directory);
    }

    /**
     * Готовит заголовок и кнопки навигации.
     * @return верхняя панель
     */
    private VBox createHeader() {
        Label title = new Label("Файловый менеджер");
        title.getStyleClass().add("headline");
        Label hint = new Label("Размеры файлов и копирование в другую папку");
        hint.getStyleClass().add("hint");
        address.setId("directory");
        address.setPromptText("Путь к папке");
        address.disableProperty().bind(busy);
        address.setOnAction(event -> openAddress());
        HBox.setHgrow(address, Priority.ALWAYS);
        HBox navigation = new HBox(8, address,
                button("open", "Открыть", this::openAddress),
                button("browse", "Выбрать папку…", this::chooseDirectory),
                button("up", "Вверх", this::openParent),
                button("refresh", "Обновить", this::refresh));
        navigation.setAlignment(Pos.CENTER_LEFT);
        VBox header = new VBox(7, title, hint, navigation);
        header.setPadding(new Insets(0, 0, 14, 0));
        return header;
    }

    /**
     * Настраивает таблицу с тремя столбцами и открытием папок двойным щелчком.
     * @return подготовленная таблица
     */
    private TableView<FileEntry> createTable() {
        table.setId("files");
        table.setPlaceholder(new Label("В папке нет записей"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().setAll(List.of(
                column("Имя", 420, FileEntry::name),
                column("Тип", 140, entry -> entry.kind().label()),
                column("Размер, байт", 175, FileEntry::sizeLabel)));
        table.setRowFactory(view -> {
            TableRow<FileEntry> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                FileEntry entry = row.getItem();
                if (!busy.get() && event.getClickCount() == 2 && entry != null
                        && entry.kind() == EntryKind.DIRECTORY) {
                    openDirectory(entry.path());
                }
            });
            return row;
        });
        return table;
    }

    /**
     * Создаёт столбец, читающий текстовое значение из снимка.
     * @param label заголовок столбца
     * @param width предпочтительная ширина
     * @param text функция получения значения
     * @return столбец таблицы снимков
     */
    private TableColumn<FileEntry, String> column(
            String label, int width, Function<FileEntry, String> text) {
        TableColumn<FileEntry, String> column = new TableColumn<>(label);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(cell -> new SimpleStringProperty(text.apply(cell.getValue())));
        return column;
    }

    /**
     * Создаёт строку состояния и кнопку копирования.
     * @return нижняя панель
     */
    private VBox createFooter() {
        status.setId("status");
        status.setWrapText(true);
        count.getStyleClass().add("hint");
        Button copy = button("copy", "Копировать…", this::copySelected);
        copy.getStyleClass().add("primary");
        copy.disableProperty().unbind();
        copy.disableProperty().bind(busy.or(table.getSelectionModel().selectedItemProperty().isNull()));
        HBox actions = new HBox(12, copy, count);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox footer = new VBox(8, actions, status);
        footer.setPadding(new Insets(13, 0, 0, 0));
        return footer;
    }

    /**
     * Создаёт кнопку, отключаемую на время выполнения задачи.
     * @param id идентификатор элемента
     * @param caption надпись кнопки
     * @param action действие
     * @return настроенная кнопка
     */
    private Button button(String id, String caption, Runnable action) {
        Button result = new Button(caption);
        result.setId(id);
        result.disableProperty().bind(busy);
        result.setOnAction(event -> action.run());
        return result;
    }

    /** Передаёт введённый путь сервису либо сообщает об ошибке синтаксиса. */
    private void openAddress() {
        try {
            if (address.getText().isBlank()) {
                setStatus("Введите путь к папке.", true);
                return;
            }
            openDirectory(Path.of(address.getText()));
        } catch (InvalidPathException exception) {
            showFailure(exception);
        }
    }

    /** Открывает каталог, выбранный в системном диалоге. */
    private void chooseDirectory() {
        chooseFolder("Открыть папку").ifPresent(this::openDirectory);
    }

    /** Переходит к родителю, если текущая папка не является корнем. */
    private void openParent() {
        if (current != null && current.getParent() != null) {
            openDirectory(current.getParent());
        } else {
            setStatus("Родительской папки нет.", false);
        }
    }

    /** Повторно считывает последний успешно открытый каталог. */
    private void refresh() {
        if (current != null) openDirectory(current);
    }

    /**
     * Запускает чтение каталога.
     * @param path запрошенный путь
     */
    private void openDirectory(Path path) {
        runTask("Чтение папки…", () -> service.browse(path), this::showDirectory);
    }

    /**
     * Устанавливает снимки и запоминает открытый путь.
     * @param view результат чтения сервиса
     */
    private void showDirectory(DirectoryView view) {
        current = view.directory();
        address.setText(current.toString());
        table.getItems().setAll(view.entries());
        long files = view.entries().stream().filter(entry -> entry.kind() == EntryKind.FILE).count();
        long missing = view.entries().stream().filter(entry -> entry.kind() == EntryKind.UNAVAILABLE).count();
        count.setText("Записей: " + view.entries().size() + "   Файлов: " + files);
        if (missing > 0) setStatus("Не удалось прочитать атрибуты записей: " + missing, true);
        else setStatus("Папка открыта. Выберите файл для копирования.", false);
    }

    /** Просит назначение и запускает копирование только для обычного файла. */
    private void copySelected() {
        FileEntry selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || selected.kind() != EntryKind.FILE) {
            setStatus("Выберите обычный файл, а не папку или ссылку.", true);
            return;
        }
        chooseFolder("Копировать в папку").ifPresent(destination ->
                runTask("Копирование…", () -> service.copy(selected.path(), destination), this::showCopy));
    }

    /**
     * Вызывает подключённый диалог папки и обрабатывает его сбой.
     * @param title заголовок диалога
     * @return результат выбора
     */
    private Optional<Path> chooseFolder(String title) {
        try {
            return folderPicker.choose(stage, current, title);
        } catch (RuntimeException exception) {
            showFailure(exception);
            return Optional.empty();
        }
    }

    /**
     * Открывает системный диалог выбора папки.
     * @param owner родительское окно
     * @param initial начальная папка или null
     * @param title заголовок диалога
     * @return выбранный каталог либо пустой результат
     */
    static Optional<Path> pickFolder(Stage owner, Path initial, String title) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        if (initial != null && Files.isDirectory(initial)) {
            chooser.setInitialDirectory(initial.toFile());
        }
        File answer = chooser.showDialog(owner);
        return Optional.ofNullable(answer).map(File::toPath);
    }

    /**
     * Выводит путь и размер новой копии.
     * @param result результат файловой операции
     */
    private void showCopy(CopyResult result) {
        setStatus("Скопировано " + result.bytes() + " байт: " + result.target(), false);
    }

    /**
     * Выполняет работу в отдельном потоке и передаёт результат в JavaFX.
     * @param pending текст на время ожидания
     * @param work фоновая операция
     * @param success обработчик результата
     * @param <T> тип результата
     */
    private <T> void runTask(String pending, Callable<T> work, Consumer<T> success) {
        if (busy.get()) return;
        busy.set(true);
        setStatus(pending, false);
        Task<T> task = new WorkTask<>(work);
        task.setOnSucceeded(event -> {
            busy.set(false);
            success.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            busy.set(false);
            showFailure(task.getException());
        });
        new Thread(task, "file-manager-worker").start();
    }

    /**
     * Передаёт файловый вызов фоновой задаче JavaFX.
     * @param <T> тип результата
     */
    private static final class WorkTask<T> extends Task<T> {
        /** Операция сервиса с возможностью возврата ошибки. */
        private final Callable<T> work;

        /**
         * Сохраняет вызов сервиса.
         * @param work фоновый вызов
         */
        private WorkTask(Callable<T> work) {
            this.work = work;
        }

        /**
         * Выполняет файловую операцию вне потока интерфейса.
         * @return результат сервиса
         * @throws Exception если файловый вызов завершился ошибкой
         */
        @Override
        protected T call() throws Exception {
            return work.call();
        }
    }

    /**
     * Показывает сообщение об ошибке и записывает причину в журнал.
     * @param exception причина сбоя
     */
    private void showFailure(Throwable exception) {
        if (current != null) address.setText(current.toString());
        setStatus(OperationMessage.describe(exception), true);
        LOG.warn("Действие не выполнено: {}", exception.toString());
    }

    /**
     * Меняет текст и оформляет ошибку.
     * @param message текст операции
     * @param error признак ошибки
     */
    private void setStatus(String message, boolean error) {
        status.setText(message);
        status.getStyleClass().setAll("label", error ? "error" : "status");
    }
}
