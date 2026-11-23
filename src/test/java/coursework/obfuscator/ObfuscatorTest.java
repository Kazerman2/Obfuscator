package coursework.obfuscator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObfuscatorTest {

    private static final String CALCULATOR = """
            public class Calculator {
                private int total;

                public int add(int value) {
                    total += value;
                    return total;
                }

                public static void main(String[] args) {
                    Calculator calculator = new Calculator();
                    for (int counter = 1; counter <= 3; counter++) {
                        calculator.add(counter);
                    }
                    System.out.println("Total: " + calculator.add(0));
                }
            }
            """;

    private static final String RARE_CONSTRUCTS = """
            import java.util.*;
            import java.util.function.*;
            import static java.lang.Math.max;

            public class Stress {
                record Point(int x, int y) {
                    Point {
                        if (x < 0) throw new IllegalArgumentException("neg");
                    }

                    int sum() {
                        return x + y;
                    }

                    static Point origin() {
                        return new Point(0, 0);
                    }
                }

                interface Visitor<R> {
                    R visit(Node node);
                }

                static class Node {
                    int value, depth;
                    int[] cells[] = new int[2][2];
                    Node next;

                    Node(int value) {
                        this.value = value;
                    }

                    <R> R accept(Visitor<R> visitor) {
                        return visitor.visit(this);
                    }
                }

                enum Op implements IntBinaryOperator {
                    PLUS {
                        @Override
                        public int applyAsInt(int left, int right) {
                            return left + right;
                        }
                    },
                    TIMES {
                        @Override
                        public int applyAsInt(int left, int right) {
                            return left * right;
                        }
                    }
                }

                @FunctionalInterface
                interface Triple {
                    int combine(int first, int second, int third);
                }

                private static int total;
                static final String label = "total";

                static int helper(int number) {
                    return number * 2;
                }

                static int helper(String text) {
                    return text.length();
                }

                public static void main(String[] args) {
                    var list = new ArrayList<Integer>();
                    int first = 1, second = first + 1, third = second + first;
                    for (int index = 0, limit = 3; index < limit; index++) {
                        list.add(index * third);
                    }
                    outer:
                    for (int row = 0; row < 3; row++) {
                        for (int col = 0; col < 3; col++) {
                            if (col == 2) continue outer;
                            if (row == 2) break outer;
                            total += row + col;
                        }
                    }
                    Point point = new Point(3, 4);
                    System.out.println(point.x() + " " + point.sum() + " " + Point.origin().y());
                    Node node = new Node(7);
                    node.next = new Node(8);
                    node.cells[1][1] = 5;
                    String shown = node.accept(n -> "node" + n.value + n.next.value + n.cells[1][1]);
                    System.out.println(shown + " " + list + " " + total + " " + label);
                    System.out.println(Op.PLUS.applyAsInt(2, 3) + " " + Op.TIMES.applyAsInt(2, 3) + " " + Op.valueOf("PLUS"));
                    Triple triple = (a, b, c) -> a * b + c;
                    System.out.println(triple.combine(2, 3, 4) + " " + max(helper(5), helper("abcd")));
                    class Local {
                        int twice(int amount) {
                            return amount * 2 + total;
                        }
                    }
                    System.out.println(new Local().twice(10));
                    Supplier<Node> make = () -> new Node(1);
                    BiFunction<Integer, Integer, Integer> add = Integer::sum;
                    Function<Integer, Node> ctor = Node::new;
                    System.out.println(make.get().value + " " + add.apply(1, 2) + " " + ctor.apply(9).value);
                    Object obj = list;
                    if (obj instanceof List<?> items && !items.isEmpty()) {
                        System.out.println("items " + items.size());
                    }
                    String kind = switch (list.size()) {
                        case 3 -> "three";
                        default -> "other";
                    };
                    System.out.println(kind);
                    try (Scanner scanner = new Scanner("12 34")) {
                        System.out.println(scanner.nextInt() + scanner.nextInt());
                    }
                }
            }
            """;

    private static final String HIERARCHY = """
            import java.util.ArrayList;
            import java.util.Comparator;
            import java.util.List;
            import java.util.function.Function;

            interface Named {
                String label();

                default String shout() {
                    return label().toUpperCase();
                }
            }

            abstract class Shape implements Named, Comparable<Shape> {
                abstract double area();

                String describe() {
                    return label() + "=" + area();
                }

                @Override
                public int compareTo(Shape other) {
                    return Double.compare(area(), other.area());
                }
            }

            class Circle extends Shape {
                private final double radius;

                Circle(double radius) {
                    this.radius = radius;
                }

                @Override
                double area() {
                    return 3 * radius * radius;
                }

                @Override
                public String label() {
                    return "circle";
                }

                @Override
                public String toString() {
                    return "round " + radius;
                }
            }

            class Square extends Shape {
                private final double side;

                Square(double side) {
                    this.side = side;
                }

                @Override
                double area() {
                    return side * side;
                }

                @Override
                public String label() {
                    return "square";
                }

                @Override
                public String toString() {
                    return "box " + side;
                }
            }

            class Box<T> {
                private final T content;

                Box(T content) {
                    this.content = content;
                }

                T open() {
                    return content;
                }
            }

            enum Level {
                LOW, HIGH;

                Level flip() {
                    return this == LOW ? HIGH : LOW;
                }
            }

            public class Main {
                static int counter;

                static int next() {
                    return ++counter;
                }

                public static void main(String[] args) throws Exception {
                    List<Shape> shapes = new ArrayList<>();
                    shapes.add(new Square(4));
                    shapes.add(new Circle(1));
                    shapes.sort(Comparator.naturalOrder());
                    for (Shape shape : shapes) {
                        System.out.println(shape.describe() + " " + shape.shout() + " " + shape);
                    }
                    Function<Shape, Double> areaOf = Shape::area;
                    System.out.println(areaOf.apply(shapes.get(0)));
                    Box<String> box = new Box<>("secret");
                    System.out.println(box.open() + " " + Level.LOW.flip() + " " + Level.valueOf("HIGH"));
                    Runnable task = new Runnable() {
                        private int calls;

                        @Override
                        public void run() {
                            calls++;
                            System.out.println("run " + calls + " " + next());
                        }
                    };
                    task.run();
                    task.run();
                    Runnable lambda = () -> System.out.println("lambda " + next());
                    lambda.run();
                    try {
                        Object text = "abc";
                        if (text instanceof String str && str.length() == 3) {
                            throw new IllegalStateException(str);
                        }
                    } catch (IllegalStateException error) {
                        System.out.println("caught " + error.getMessage());
                    }
                }
            }
            """;

    @Test
    void renamesClassMethodsAndVariables(@TempDir Path dir) throws Exception {
        Path source = write(dir.resolve("in"), "Calculator.java", CALCULATOR);
        ObfuscationResult result = new Obfuscator().obfuscate(List.of(source), dir.resolve("out"));

        assertEquals(1, result.files().size());
        String fileName = result.files().get(0).getFileName().toString();
        assertFalse(fileName.contains("Calculator"));
        String text = Files.readString(result.files().get(0));
        for (String oldName : List.of("Calculator", "calculator", "total", "add", "value", "counter")) {
            assertFalse(text.contains(oldName), oldName + " остался в тексте");
        }
        assertTrue(text.contains("main"));
        assertTrue(text.contains("class " + fileName.replace(".java", "")));
        assertEquals("Total: 6", run(dir.resolve("in")).trim());
        assertEquals("Total: 6", run(dir.resolve("out")).trim());
    }

    @Test
    void keepsBehaviourOfComplexProgram(@TempDir Path dir) throws Exception {
        write(dir.resolve("in"), "Main.java", HIERARCHY);
        String expected = run(dir.resolve("in"));

        for (NameStyle style : NameStyle.values()) {
            Path out = dir.resolve("out-" + style.name());
            new Obfuscator(style, List.of()).obfuscate(List.of(dir.resolve("in")), out);
            assertEquals(expected, run(out), "Вывод изменился для стиля " + style);
            String text = Files.readString(Files.list(out).filter(p -> p.toString().endsWith(".java")).findFirst().orElseThrow());
            for (String oldName : List.of("Shape", "Circle", "Square", "radius", "describe", "area", "Box", "open", "Named", "shout")) {
                assertFalse(text.contains(oldName), oldName + " остался в тексте");
            }
            // Имена, закреплённые из-за библиотек и поведения, сохраняются
            for (String kept : List.of("compareTo", "toString", "run", "LOW", "HIGH", "main")) {
                assertTrue(text.contains(kept), kept + " должен сохраниться");
            }
        }
    }

    @Test
    void keepsBehaviourOnRareConstructs(@TempDir Path dir) throws Exception {
        write(dir.resolve("in"), "Stress.java", RARE_CONSTRUCTS);
        String expected = run(dir.resolve("in"));
        for (NameStyle style : NameStyle.values()) {
            Path out = dir.resolve("out-" + style.name());
            new Obfuscator(style, List.of()).obfuscate(List.of(dir.resolve("in")), out);
            assertEquals(expected, run(out), "Вывод изменился для стиля " + style);
        }
    }

    @Test
    void handlesSeveralFilesAndPackages(@TempDir Path dir) throws Exception {
        Path in = dir.resolve("in");
        write(in, "app/Main.java", """
                package app;

                import app.util.Helper;
                import static app.util.Helper.twice;

                public class Main {
                    public static void main(String[] args) {
                        Helper helper = new Helper(21);
                        System.out.println(helper.value() + " " + twice(4) + " " + Helper.LIMIT);
                    }
                }
                """);
        write(in, "app/util/Helper.java", """
                package app.util;

                public class Helper {
                    public static final int LIMIT = 100;
                    private final int amount;

                    public Helper(int amount) {
                        this.amount = amount;
                    }

                    public int value() {
                        return amount * 2;
                    }

                    public static int twice(int number) {
                        return number * 2;
                    }
                }
                """);
        ObfuscationResult result = new Obfuscator().obfuscate(List.of(in), dir.resolve("out"));

        assertEquals(2, result.files().size());
        assertFalse(Files.exists(dir.resolve("out/app/Main.java")));
        assertFalse(Files.exists(dir.resolve("out/app/util/Helper.java")));
        assertEquals(run(in), run(dir.resolve("out")));
        assertTrue(Files.exists(result.mappingFile()));
    }

    @Test
    void rejectsInvalidSource(@TempDir Path dir) throws IOException {
        Path source = write(dir, "Broken.java", "public class Broken { void f( { } }");
        assertThrows(ObfuscationException.class, () -> new Obfuscator().obfuscate(List.of(source), dir.resolve("out")));
    }

    @Test
    void rejectsNonJavaInput(@TempDir Path dir) throws IOException {
        Path file = write(dir, "notes.txt", "text");
        assertThrows(ObfuscationException.class, () -> new Obfuscator().obfuscate(List.of(file), dir.resolve("out")));
    }

    @Test
    void refusesToOverwriteSources(@TempDir Path dir) throws IOException {
        Path source = write(dir, "Calculator.java", CALCULATOR);
        assertThrows(ObfuscationException.class, () -> new Obfuscator().obfuscate(List.of(source), dir));
    }

    @Test
    void ignoresNamesInsideCommentsAndStrings(@TempDir Path dir) throws Exception {
        Path source = write(dir.resolve("in"), "Greeter.java", """
                public class Greeter {
                    // greeter greet
                    String greet(String name) {
                        return "greet " + name; /* greet */
                    }

                    public static void main(String[] args) {
                        System.out.println(new Greeter().greet("greet"));
                    }
                }
                """);
        ObfuscationResult result = new Obfuscator().obfuscate(List.of(source), dir.resolve("out"));
        String text = Files.readString(result.files().get(0));
        assertTrue(text.contains("// greeter greet"));
        assertTrue(text.contains("\"greet \""));
        assertEquals("greet greet", run(dir.resolve("out")).trim());
    }

    @Test
    void locatorSkipsCommentsAndLiterals() {
        String text = "/* foo */ String s = \"foo\"; char c = 'f'; // foo\nint foo = 1;";
        assertEquals(text.lastIndexOf("foo"), IdentifierLocator.find(text, "foo", 0));
        assertEquals(-1, IdentifierLocator.find("int foobar;", "foo", 0));
    }

    @Test
    void generatorsReturnUniqueValidNames() {
        for (NameStyle style : NameStyle.values()) {
            Set<String> reserved = new HashSet<>(Set.of("a", "b", "A", "IlIl"));
            NameGenerator generator = style.create(reserved);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 2000; i++) {
                String name = generator.next(i % 3 == 0);
                assertTrue(seen.add(name), "повтор имени " + name);
                assertFalse(reserved.contains(name));
                assertTrue(javax.lang.model.SourceVersion.isIdentifier(name));
                assertFalse(javax.lang.model.SourceVersion.isKeyword(name));
            }
        }
    }

    @Test
    void sequentialGeneratorCountsLikeSpreadsheetColumns() {
        assertEquals("a", SequentialNameGenerator.toLetters(0, false));
        assertEquals("z", SequentialNameGenerator.toLetters(25, false));
        assertEquals("aa", SequentialNameGenerator.toLetters(26, false));
        assertEquals("AB", SequentialNameGenerator.toLetters(27, true));
    }

    // Запись файла с созданием промежуточных папок
    private static Path write(Path root, String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    // Компиляция всех файлов папки, запуск единственного main и перехват вывода
    private static String run(Path dir) throws Exception {
        Path classes = Files.createTempDirectory(dir.getParent(), "classes");
        List<String> arguments = new ArrayList<>(List.of("-d", classes.toString(), "-proc:none"));
        try (Stream<Path> files = Files.walk(dir)) {
            files.filter(p -> p.toString().endsWith(".java")).forEach(p -> arguments.add(p.toString()));
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertEquals(0, compiler.run(null, null, null, arguments.toArray(String[]::new)), "код не компилируется");

        try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()});
             Stream<Path> classFiles = Files.walk(classes)) {
            List<String> classNames = classFiles.filter(p -> p.toString().endsWith(".class"))
                    .map(p -> classes.relativize(p).toString().replace(".class", "").replace('/', '.').replace('\\', '.'))
                    .filter(name -> !name.contains("$")).sorted().toList();
            for (String className : classNames) {
                Class<?> type = loader.loadClass(className);
                Method main = findMain(type);
                if (main != null) {
                    return invoke(main);
                }
            }
        }
        throw new AssertionError("main не найден");
    }

    private static Method findMain(Class<?> type) {
        try {
            return type.getMethod("main", String[].class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static String invoke(Method main) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true));
        try {
            main.invoke(null, (Object) new String[0]);
        } finally {
            System.setOut(original);
        }
        return buffer.toString();
    }
}
