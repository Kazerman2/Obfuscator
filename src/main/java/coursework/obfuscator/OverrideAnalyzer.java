package coursework.obfuscator;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Второй проход: объединяет методы, связанные переопределением, и закрепляет имена
 * методов, которые переопределяют код библиотек.
 */
final class OverrideAnalyzer {

    private final SymbolTable table;
    private final Elements elements;

    OverrideAnalyzer(SymbolTable table, Elements elements) {
        this.table = table;
        this.elements = elements;
    }

    void analyze() {
        for (TypeElement type : table.types()) {
            List<ExecutableElement> methods = new ArrayList<>();
            boolean unresolved = collect(type, methods, new HashSet<>());
            for (ExecutableElement overrider : methods) {
                if (table.isDeclared(overrider)) {
                    link(type, overrider, methods, unresolved);
                }
            }
        }
    }

    private void link(TypeElement type, ExecutableElement overrider, List<ExecutableElement> methods,
                      boolean unresolved) {
        // Предок не найден: неизвестно, что метод переопределяет, поэтому имя сохраняется
        if (unresolved && type.equals(overrider.getEnclosingElement()) && isOverridable(overrider)) {
            table.pin(overrider);
        }
        for (ExecutableElement overridden : methods) {
            boolean sameName = overrider.getSimpleName().contentEquals(overridden.getSimpleName());
            if (overrider != overridden && sameName && elements.overrides(overrider, overridden, type)) {
                if (table.isDeclared(overridden)) {
                    table.union(overrider, overridden);
                } else {
                    table.pin(overrider);
                }
            }
        }
    }

    private static boolean isOverridable(ExecutableElement method) {
        return !method.getModifiers().contains(Modifier.STATIC) && !method.getModifiers().contains(Modifier.PRIVATE);
    }

    // Собирает методы типа и всех его предков; true, если какой-то предок не удалось разрешить
    private boolean collect(TypeElement type, List<ExecutableElement> result, Set<TypeElement> visited) {
        if (!visited.add(type)) {
            return false;
        }
        result.addAll(ElementFilter.methodsIn(type.getEnclosedElements()));
        List<TypeMirror> parents = new ArrayList<>(type.getInterfaces());
        parents.add(type.getSuperclass());
        boolean unresolved = false;
        for (TypeMirror parentType : parents) {
            if (parentType.getKind() == TypeKind.ERROR) {
                unresolved = true;
            } else if (parentType instanceof DeclaredType declared && declared.asElement() instanceof TypeElement parent) {
                unresolved |= collect(parent, result, visited);
            }
        }
        return unresolved;
    }
}
