# Файловый менеджер

Курсовая, вариант 8. Балабанов Михаил, ИБ-2511.

В окне можно открыть папку, посмотреть размер каждого файла в байтах и скопировать выбранный файл. Если имя в папке назначения занято, программа ничего не перезаписывает.

### Запуск из исходников

Нужен JDK 17. Запуск на Windows:

    .\gradlew.bat runGui

На Linux: ./gradlew runGui. Для первого запуска Gradle нужны зависимости.

### Сборка и проверка

    .\gradlew.bat clean build javadoc
    java -jar build/libs/file-manager.jar list "путь к папке"
    java -jar build/libs/file-manager.jar copy "путь к файлу" "куда копировать"

В исходном архиве HTML-документация находится в docs/javadoc/index.html. После сборки она также появляется в build/docs/javadoc/index.html. Там же в build/reports/tests/test/index.html — отчёт JUnit.

Готовый ZIP для Windows x64 распаковывается целиком. В нём запуск через start.bat, установка Java не нужна. Файл logs/file-manager.log создаётся при работе.

Размер — длина файла, а не место, занятое кластерами на диске. Папки и ссылки не копируются.
