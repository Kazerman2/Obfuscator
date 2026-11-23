package coursework.obfuscator;

import javafx.application.Application;

/**
 * Точка входа. Отдельный класс без наследования от Application нужен, чтобы приложение
 * запускалось из jar-файла и из IDE без настройки модулей JavaFX.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(ObfuscatorApp.class, args);
    }
}
