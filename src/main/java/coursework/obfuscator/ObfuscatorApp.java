package coursework.obfuscator;

import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Окно приложения: выбор файлов, настройка параметров и запуск обфускации.
 */
public class ObfuscatorApp extends Application {

    private static final Logger LOGGER = LogManager.getLogger(ObfuscatorApp.class);

    private final ObservableList<Path> inputs = FXCollections.observableArrayList();
    private final ListView<Path> inputList = new ListView<>(inputs);
    private final TextField outputField = new TextField();
    private final TextField librariesField = new TextField();
    private final ComboBox<NameStyle> styleBox = new ComboBox<>(FXCollections.observableArrayList(NameStyle.values()));
    private final TextArea logArea = new TextArea();
    private final Button runButton = new Button("Обфусцировать");

    @Override
    public void start(Stage stage) {
        LOGGER.info("Приложение запущено");

        // Список исходных файлов и кнопки управления им
        inputList.setPlaceholder(new Label("Добавьте файлы .java или папку с исходным кодом"));
        inputList.setPrefHeight(150);
        Button addFilesButton = new Button("Добавить файлы...");
        Button addFolderButton = new Button("Добавить папку...");
        Button removeButton = new Button("Убрать");
        Button clearButton = new Button("Очистить");
        addFilesButton.setOnAction(event -> addFiles(stage));
        addFolderButton.setOnAction(event -> addFolder(stage));
        removeButton.setOnAction(event -> removeSelected());
        clearButton.setOnAction(event -> inputs.clear());
        HBox inputButtons = new HBox(8, addFilesButton, addFolderButton, removeButton, clearButton);

        // Папка результата
        outputField.setPromptText("Папка для обфусцированных файлов");
        HBox.setHgrow(outputField, Priority.ALWAYS);
        Button outputButton = new Button("Обзор...");
        outputButton.setOnAction(event -> chooseOutput(stage));
        HBox outputRow = new HBox(8, outputField, outputButton);

        // Параметры обфускации
        styleBox.getSelectionModel().selectFirst();
        librariesField.setPromptText("Необязательно: jar-файлы через «" + File.pathSeparator + "»");

        // Запуск и журнал
        runButton.setDefaultButton(true);
        runButton.setOnAction(event -> runObfuscation());
        logArea.setEditable(false);
        VBox.setVgrow(logArea, Priority.ALWAYS);

        VBox root = new VBox(8,
                new Label("Исходные файлы"), inputList, inputButtons,
                new Label("Папка результата"), outputRow,
                new Label("Стиль новых имён"), styleBox,
                new Label("Библиотеки проекта (classpath)"), librariesField,
                runButton,
                new Label("Журнал"), logArea);
        root.setPadding(new Insets(12));

        stage.setTitle("Обфускатор Java");
        stage.setScene(new Scene(root, 640, 720));
        stage.setOnCloseRequest(event -> LOGGER.info("Приложение закрыто"));
        stage.show();
    }

    private void addFiles(Stage stage) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выбор файлов Java");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Исходный код Java (*.java)", "*.java"));
        List<File> files = chooser.showOpenMultipleDialog(stage);
        if (files != null) {
            files.forEach(file -> addInput(file.toPath()));
        }
    }

    private void addFolder(Stage stage) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Папка с исходным кодом");
        File folder = chooser.showDialog(stage);
        if (folder != null) {
            addInput(folder.toPath());
        }
    }

    private void addInput(Path path) {
        if (!inputs.contains(path)) {
            inputs.add(path);
        }
    }

    private void removeSelected() {
        Path selected = inputList.getSelectionModel().getSelectedItem();
        if (selected != null) {
            inputs.remove(selected);
        }
    }

    private void chooseOutput(Stage stage) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Папка результата");
        File folder = chooser.showDialog(stage);
        if (folder != null) {
            outputField.setText(folder.getAbsolutePath());
        }
    }

    // Обфускация идёт в отдельном потоке, чтобы окно не зависало
    private void runObfuscation() {
        if (inputs.isEmpty() || outputField.getText().isBlank()) {
            new Alert(Alert.AlertType.WARNING, "Укажите исходные файлы и папку результата").showAndWait();
            return;
        }
        List<Path> sources = List.copyOf(inputs);
        Path output = Path.of(outputField.getText().trim());
        List<Path> libraries = Arrays.stream(librariesField.getText().split(File.pathSeparator))
                .map(String::trim)
                .filter(text -> !text.isEmpty())
                .map(Path::of)
                .toList();
        Obfuscator obfuscator = new Obfuscator(styleBox.getValue(), libraries);

        Task<ObfuscationResult> task = new Task<>() {
            @Override
            protected ObfuscationResult call() throws Exception {
                return obfuscator.obfuscate(sources, output);
            }
        };
        task.setOnSucceeded(event -> {
            showResult(task.getValue());
            runButton.setDisable(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            LOGGER.error("Обфускация не выполнена", error);
            logArea.appendText("Ошибка: " + error.getMessage() + System.lineSeparator());
            runButton.setDisable(false);
        });

        logArea.clear();
        logArea.appendText("Обфускация запущена..." + System.lineSeparator());
        runButton.setDisable(true);
        Thread thread = new Thread(task, "obfuscation");
        thread.setDaemon(true);
        thread.start();
    }

    private void showResult(ObfuscationResult result) {
        logArea.appendText("Готово. Создано файлов: " + result.files().size() + System.lineSeparator());
        result.files().forEach(file -> logArea.appendText("  " + file + System.lineSeparator()));
        logArea.appendText("Переименований: " + result.mapping().size() + System.lineSeparator());
        logArea.appendText("Карта переименований: " + result.mappingFile() + System.lineSeparator());
        result.warnings().forEach(warning -> logArea.appendText("Предупреждение: " + warning + System.lineSeparator()));
    }
}
