package coursework.obfuscator;

import java.nio.file.Path;
import java.util.List;

/**
 * Итог обфускации: созданные файлы, файл карты переименований, строки карты и предупреждения.
 */
public record ObfuscationResult(List<Path> files, Path mappingFile, List<String> mapping, List<String> warnings) {
}
