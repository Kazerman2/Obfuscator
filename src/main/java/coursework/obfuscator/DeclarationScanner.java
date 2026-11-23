package coursework.obfuscator;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePathScanner;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.Elements;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Первый проход: находит объявления классов, методов и переменных и позиции их имён.
 */
final class DeclarationScanner extends TreePathScanner<Void, Void> {

    private static final Set<ElementKind> VARIABLE_KINDS = EnumSet.of(
            ElementKind.FIELD, ElementKind.PARAMETER, ElementKind.LOCAL_VARIABLE,
            ElementKind.EXCEPTION_PARAMETER, ElementKind.RESOURCE_VARIABLE,
            ElementKind.BINDING_VARIABLE, ElementKind.ENUM_CONSTANT);

    private final SymbolTable table;
    private final Elements elements;
    private final UnitContext context;
    // Конец последнего объявления для каждого общего типа: int a, b;
    private final Map<Tree, Integer> sharedTypeEnds = new HashMap<>();

    DeclarationScanner(SymbolTable table, Elements elements, UnitContext context) {
        this.table = table;
        this.elements = elements;
        this.context = context;
    }

    @Override
    public Void visitClass(ClassTree node, Void unused) {
        Element element = context.trees().getElement(getCurrentPath());
        if (element instanceof TypeElement type) {
            table.registerType(type);
            // Анонимные классы не имеют имени и не переименовываются
            if (!type.getSimpleName().isEmpty()) {
                table.declare(type);
                int modifiersEnd = context.end(node.getModifiers());
                addName(type, type.getSimpleName().toString(), modifiersEnd, context.start(node));
            }
        }
        return super.visitClass(node, unused);
    }

    @Override
    public Void visitMethod(MethodTree node, Void unused) {
        Element element = context.trees().getElement(getCurrentPath());
        // Сгенерированные компилятором члены не имеют текста в файле
        if (element instanceof ExecutableElement method && elements.getOrigin(method) == Elements.Origin.EXPLICIT) {
            Element owner = method.getEnclosingElement();
            if (method.getKind() == ElementKind.CONSTRUCTOR) {
                // Имя конструктора совпадает с именем класса и меняется вместе с ним
                addName(owner, owner.getSimpleName().toString(), context.start(node), context.start(node));
            } else if (method.getKind() == ElementKind.METHOD) {
                declareMethod(node, method, owner);
            }
        }
        return super.visitMethod(node, unused);
    }

    private void declareMethod(MethodTree node, ExecutableElement method, Element owner) {
        table.declare(method);
        if (isMain(method) || owner.getKind() == ElementKind.ANNOTATION_TYPE || isRecordAccessor(method, owner)) {
            table.pin(method);
        }
        Tree returnType = node.getReturnType();
        int from = returnType == null ? -1 : context.end(returnType);
        addName(method, method.getSimpleName().toString(), from, context.start(node));
    }

    @Override
    public Void visitVariable(VariableTree node, Void unused) {
        Element element = context.trees().getElement(getCurrentPath());
        if (element instanceof VariableElement variable && VARIABLE_KINDS.contains(variable.getKind())) {
            table.declare(variable);
            if (mustKeepName(variable)) {
                table.pin(variable);
            } else {
                // Поиск от начала типа: у int[] a[] конец типа лежит уже после имени
                Tree type = node.getType();
                int from = type == null ? -1 : context.start(type);
                from = Math.max(from, lastSharedEnd(type));
                addName(variable, variable.getSimpleName().toString(), from, context.start(node));
                rememberSharedEnd(type, node);
            }
        }
        return super.visitVariable(node, unused);
    }

    private int lastSharedEnd(Tree type) {
        return type == null ? -1 : sharedTypeEnds.getOrDefault(type, -1);
    }

    private void rememberSharedEnd(Tree type, VariableTree node) {
        if (type != null) {
            sharedTypeEnds.put(type, context.end(node));
        }
    }

    // Имена, которые нельзя менять без изменения поведения программы
    private static boolean mustKeepName(VariableElement variable) {
        Element owner = variable.getEnclosingElement();
        boolean recordField = variable.getKind() == ElementKind.FIELD
                && !variable.getModifiers().contains(Modifier.STATIC)
                && owner.getKind() == ElementKind.RECORD;
        boolean recordConstructorParameter = variable.getKind() == ElementKind.PARAMETER
                && owner.getKind() == ElementKind.CONSTRUCTOR
                && owner.getEnclosingElement().getKind() == ElementKind.RECORD;
        return variable.getKind() == ElementKind.ENUM_CONSTANT
                || variable.getSimpleName().contentEquals("serialVersionUID")
                || recordField
                || recordConstructorParameter;
    }

    private static boolean isMain(ExecutableElement method) {
        return method.getSimpleName().contentEquals("main")
                && method.getModifiers().contains(Modifier.STATIC)
                && method.getParameters().size() == 1;
    }

    private static boolean isRecordAccessor(ExecutableElement method, Element owner) {
        if (owner instanceof TypeElement type && type.getKind() == ElementKind.RECORD
                && method.getParameters().isEmpty()) {
            return type.getRecordComponents().stream()
                    .anyMatch(component -> component.getSimpleName().contentEquals(method.getSimpleName()));
        }
        return false;
    }

    // Ищет имя в тексте и записывает его позицию; если основная точка неизвестна, берёт запасную
    private void addName(Element owner, String name, int primaryFrom, int fallbackFrom) {
        int position = IdentifierLocator.find(context.text(), name, primaryFrom >= 0 ? primaryFrom : fallbackFrom);
        if (position < 0) {
            position = IdentifierLocator.find(context.text(), name, fallbackFrom);
        }
        if (position < 0) {
            throw new ObfuscationException("Не найдено объявление «" + name + "» в файле " + context.file());
        }
        table.addOccurrence(context.file(), position, position + name.length(), owner);
    }
}
