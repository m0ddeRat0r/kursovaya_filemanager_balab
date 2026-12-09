package ru.spbgut.filemanager;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.spbgut.filemanager.ui.FileManagerApp;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;

/** Запускает JavaFX либо выполняет одну файловую команду из консоли. */
public final class Main {
    /** Журнал ошибок консольных операций. */
    private static final Logger LOG = LogManager.getLogger(Main.class);

    /** Класс точки входа не создаётся. */
    private Main() { }

    /**
     * Выбирает способ работы по первому аргументу.
     * @param args аргументы команды
     */
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--gui")) {
            if (args.length > 2) {
                System.err.println("Укажите не больше одной начальной папки.");
                System.exit(2);
            }
            FileManagerApp.open(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        int status = run(args, System.out, System.err);
        if (status != 0) System.exit(status);
    }

    /**
     * Выполняет консольную команду без завершения JVM.
     * @param args аргументы команды
     * @param out поток результата
     * @param err поток диагностических сообщений
     * @return 0 при успехе, 1 при ошибке операции, 2 при неверных аргументах
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args.length == 0 || (args.length == 1 && args[0].equals("--help"))) {
                printHelp(out);
                return 0;
            }
            FileService service = new FileService();
            if (args[0].equals("list") && args.length == 2) {
                printRows(service.browse(Path.of(args[1])), out);
                return 0;
            }
            if (args[0].equals("copy") && args.length == 3) {
                CopyResult result = service.copy(Path.of(args[1]), Path.of(args[2]));
                out.println("Скопировано: " + result.target() + " (" + result.bytes() + " байт)");
                return 0;
            }
            err.println("Неверная команда. Справка: --help");
            return 2;
        } catch (InvalidPathException exception) {
            err.println(OperationMessage.describe(exception));
            return 2;
        } catch (IOException | SecurityException exception) {
            LOG.warn("Команда не выполнена: {}", exception.toString());
            err.println(OperationMessage.describe(exception));
            return 1;
        }
    }

    /**
     * Выводит таблицу размеров; журнал ведётся отдельно в stderr.
     * @param view результат чтения папки
     * @param out поток вывода
     */
    private static void printRows(DirectoryView view, PrintStream out) {
        out.println("Размер, байт\tТип\tИмя");
        for (FileEntry entry : view.entries()) {
            out.printf("%s\t%s\t%s%n", entry.sizeLabel(), entry.kind().label(), entry.name());
        }
    }

    /**
     * Печатает доступные команды.
     * @param out поток вывода
     */
    private static void printHelp(PrintStream out) {
        out.println("Файловый менеджер — вариант 8");
        out.println("  java -jar file-manager.jar list <папка>");
        out.println("  java -jar file-manager.jar copy <файл> <папка назначения>");
        out.println("  Графическое окно: start.bat или gradlew runGui");
    }
}
