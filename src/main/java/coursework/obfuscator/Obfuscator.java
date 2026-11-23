package coursework.obfuscator;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Обфускатор исходного кода Java: переименовывает классы, методы и переменные
 * и сохраняет результат в отдельную папку вместе с картой переименований.
 */
public final class Obfuscator {

    private static final Logger LOGGER = LogManager.getLogger(Obfuscator.class);
    private static final String MAPPING_FILE = "mapping.txt";
    // Ошибки поиска символов допустимы: библиотеки могут быть не подключены
    private static final List<String> TOLERATED_ERRORS = List.of(
            "compiler.err.cant.resolve", "compiler.err.doesnt.exist", "compiler.err.cant.access");

    private final NameStyle style;
    private final List<Path> classpath;

    public Obfuscator() {
        this(NameStyle.SEQUENTIAL, List.of());
    }

    public Obfuscator(NameStyle style, List<Path> classpath) {
        this.style = style;
        this.classpath = List.copyOf(classpath);
    }

    /**
     * Обфусцирует файлы и папки из inputs и записывает результат в outputDir.
     */
    public ObfuscationResult obfuscate(List<Path> inputs, Path outputDir) throws IOException {
        Path output = outputDir.toAbsolutePath().normalize();
        List<SourceFile> sources = readSources(inputs);
        for (SourceFile source : sources) {
            if (source.path().startsWith(output)) {
                throw new ObfuscationException("Папка результата не должна содержать исходные файлы: " + output);
            }
        }
        LOGGER.info("Файлов на входе: {}, стиль имён: {}", sources.size(), style.name());

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavacTask task = createTask(sources, diagnostics);
        List<CompilationUnitTree> units = new ArrayList<>();
        task.parse().forEach(units::add);
        task.analyze();
        List<String> warnings = checkDiagnostics(diagnostics);

        Trees trees = Trees.instance(task);
        SymbolTable table = new SymbolTable();
        Map<URI, SourceFile> byUri = new HashMap<>();
        sources.forEach(source -> byUri.put(source.path().toUri(), source));

        List<UnitContext> contexts = new ArrayList<>();
        for (CompilationUnitTree unit : units) {
            SourceFile source = byUri.get(unit.getSourceFile().toUri());
            contexts.add(new UnitContext(trees, unit, source.text(), source.path().toUri()));
        }
        contexts.forEach(c -> new DeclarationScanner(table, task.getElements(), c).scan(new TreePath(c.unit()), null));
        new OverrideAnalyzer(table, task.getElements()).analyze();
        contexts.forEach(c -> new ReferenceScanner(table, c).scan(new TreePath(c.unit()), null));

        Map<Element, String> names = table.assignNames(style.create(table.usedNames()));
        LOGGER.info("Переименовано элементов: {}", names.size());

        List<Path> written = new ArrayList<>();
        for (UnitContext c : contexts) {
            SourceFile source = byUri.get(c.file());
            String text = rewrite(source.text(), table.occurrencesOf(c.file()).values(), names);
            Path target = output.resolve(renamedPath(source, c, names));
            Files.createDirectories(target.getParent());
            Files.writeString(target, text, StandardCharsets.UTF_8);
            written.add(target);
            LOGGER.info("Записан файл {}", target);
        }
        List<String> mapping = buildMapping(names);
        Path mappingFile = output.resolve(MAPPING_FILE);
        Files.write(mappingFile, mapping, StandardCharsets.UTF_8);
        return new ObfuscationResult(written, mappingFile, mapping, warnings);
    }

    // Чтение входных путей: файлы .java и папки с ними
    private List<SourceFile> readSources(List<Path> inputs) throws IOException {
        Map<Path, SourceFile> result = new LinkedHashMap<>();
        for (Path input : inputs) {
            Path absolute = input.toAbsolutePath().normalize();
            if (Files.isDirectory(absolute)) {
                try (Stream<Path> walk = Files.walk(absolute)) {
                    for (Path file : walk.filter(Obfuscator::isJavaFile).sorted().toList()) {
                        result.putIfAbsent(file, read(file, absolute.relativize(file)));
                    }
                }
            } else if (isJavaFile(absolute)) {
                result.putIfAbsent(absolute, read(absolute, absolute.getFileName()));
            } else {
                throw new ObfuscationException("Ожидался файл .java или папка: " + input);
            }
        }
        if (result.isEmpty()) {
            throw new ObfuscationException("Не найдено ни одного файла .java");
        }
        return new ArrayList<>(result.values());
    }

    private static boolean isJavaFile(Path path) {
        return Files.isRegularFile(path) && path.getFileName().toString().endsWith(".java");
    }

    private static SourceFile read(Path file, Path relative) throws IOException {
        return new SourceFile(file, relative, Files.readString(file, StandardCharsets.UTF_8));
    }

    // Подготовка задачи компилятора: разбор и семантический анализ без генерации классов
    private JavacTask createTask(List<SourceFile> sources, DiagnosticCollector<JavaFileObject> diagnostics) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new ObfuscationException("Компилятор не найден: запустите программу на JDK, а не на JRE");
        }
        List<String> options = new ArrayList<>(List.of("-proc:none", "-Xlint:none"));
        if (!classpath.isEmpty()) {
            options.add("-classpath");
            options.add(classpath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
        }
        List<JavaFileObject> files = sources.stream().<JavaFileObject>map(MemoryFile::new).toList();
        return (JavacTask) compiler.getTask(null, null, diagnostics, options, null, files);
    }

    // Синтаксические и смысловые ошибки прерывают работу, нехватка библиотек даёт предупреждение
    private static List<String> checkDiagnostics(DiagnosticCollector<JavaFileObject> diagnostics) {
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() != Diagnostic.Kind.ERROR) {
                continue;
            }
            String source = diagnostic.getSource() == null ? "" : new File(diagnostic.getSource().getName()).getName();
            String line = source + ":" + diagnostic.getLineNumber() + ": " + diagnostic.getMessage(null);
            boolean tolerated = TOLERATED_ERRORS.stream().anyMatch(diagnostic.getCode()::startsWith);
            (tolerated ? warnings : errors).add(line);
        }
        if (!errors.isEmpty()) {
            throw new ObfuscationException("Исходный код содержит ошибки:\n" + String.join("\n", errors));
        }
        warnings.forEach(warning -> LOGGER.warn("Предупреждение компилятора: {}", warning));
        return warnings;
    }

    // Замена имён с конца файла, чтобы не сдвигались ещё не обработанные позиции
    private static String rewrite(String text, Iterable<SymbolTable.Occurrence> occurrences, Map<Element, String> names) {
        List<SymbolTable.Occurrence> sorted = new ArrayList<>();
        occurrences.forEach(sorted::add);
        StringBuilder builder = new StringBuilder(text);
        for (int i = sorted.size() - 1; i >= 0; i--) {
            SymbolTable.Occurrence occurrence = sorted.get(i);
            String newName = names.get(occurrence.element());
            if (newName == null) {
                continue;
            }
            String oldName = occurrence.element().getSimpleName().toString();
            if (occurrence.end() - occurrence.start() != oldName.length() || !text.startsWith(oldName, occurrence.start())) {
                throw new ObfuscationException("Позиция имени «" + oldName + "» определена неверно: " + occurrence.start());
            }
            builder.replace(occurrence.start(), occurrence.end(), newName);
        }
        return builder.toString();
    }

    // Файл переименовывается, если в нём есть класс верхнего уровня с таким же именем, как у файла
    private static Path renamedPath(SourceFile source, UnitContext context, Map<Element, String> names) {
        String fileName = source.relative().getFileName().toString();
        String stem = fileName.substring(0, fileName.length() - ".java".length());
        for (Tree declaration : context.unit().getTypeDecls()) {
            if (declaration instanceof ClassTree) {
                Element element = context.trees().getElement(context.trees().getPath(context.unit(), declaration));
                if (element != null && element.getSimpleName().contentEquals(stem) && names.containsKey(element)) {
                    return source.relative().resolveSibling(names.get(element) + ".java");
                }
            }
        }
        return source.relative();
    }

    // Карта переименований: вид элемента, старый путь и новое имя
    private static List<String> buildMapping(Map<Element, String> names) {
        List<String> lines = new ArrayList<>();
        names.forEach((element, newName) -> lines.add(kindName(element) + " " + pathOf(element) + " -> " + newName));
        return lines;
    }

    private static String kindName(Element element) {
        return switch (element.getKind()) {
            case METHOD -> "метод";
            case FIELD -> "поле";
            case PARAMETER -> "параметр";
            case LOCAL_VARIABLE, EXCEPTION_PARAMETER, RESOURCE_VARIABLE, BINDING_VARIABLE -> "переменная";
            default -> "класс";
        };
    }

    private static String pathOf(Element element) {
        Deque<String> parts = new ArrayDeque<>();
        for (Element current = element; current != null && current.getKind() != ElementKind.PACKAGE;
             current = current.getEnclosingElement()) {
            parts.addFirst(current.getSimpleName().isEmpty() ? "<anon>" : current.getSimpleName().toString());
        }
        return String.join(".", parts);
    }

    // Файл в памяти: текст уже прочитан, поэтому позиции компилятора совпадают с нашими
    private static final class MemoryFile extends SimpleJavaFileObject {

        private final String text;

        MemoryFile(SourceFile source) {
            super(source.path().toUri(), Kind.SOURCE);
            this.text = source.text();
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return text;
        }
    }
}
