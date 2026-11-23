package coursework.obfuscator;

import java.nio.file.Path;

/**
 * Исходный файл: абсолютный путь, путь относительно корня ввода и текст.
 */
public record SourceFile(Path path, Path relative, String text) {
}
