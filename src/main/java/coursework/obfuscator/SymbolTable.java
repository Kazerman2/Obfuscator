package coursework.obfuscator;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/**
 * Таблица символов: объявленные элементы, группы связанных методов, неизменяемые имена
 * и места, где имена встречаются в тексте.
 */
final class SymbolTable {

    /**
     * Место в тексте файла, где записано имя элемента.
     */
    record Occurrence(int start, int end, Element element) {
    }

    // Объявленные элементы; значение - родитель в системе непересекающихся множеств
    private final Map<Element, Element> parent = new LinkedHashMap<>();
    private final Set<Element> pinned = new HashSet<>();
    private final List<TypeElement> types = new ArrayList<>();
    private final Set<String> usedNames = new HashSet<>();
    private final Map<URI, TreeMap<Integer, Occurrence>> occurrences = new HashMap<>();

    void declare(Element element) {
        parent.putIfAbsent(element, element);
        usedNames.add(element.getSimpleName().toString());
    }

    boolean isDeclared(Element element) {
        return element != null && parent.containsKey(element);
    }

    // Имя элемента останется прежним вместе со всей группой связанных методов
    void pin(Element element) {
        pinned.add(element);
    }

    void registerType(TypeElement type) {
        types.add(type);
    }

    List<TypeElement> types() {
        return types;
    }

    void useName(String name) {
        usedNames.add(name);
    }

    Set<String> usedNames() {
        return usedNames;
    }

    // Объединяет методы, которые должны получить одно и то же имя
    void union(Element first, Element second) {
        Element firstRoot = find(first);
        Element secondRoot = find(second);
        if (firstRoot != secondRoot) {
            parent.put(firstRoot, secondRoot);
        }
    }

    private Element find(Element element) {
        Element root = element;
        while (parent.get(root) != root) {
            root = parent.get(root);
        }
        return root;
    }

    void addOccurrence(URI file, int start, int end, Element element) {
        if (start >= 0 && end > start) {
            occurrences.computeIfAbsent(file, key -> new TreeMap<>())
                    .put(start, new Occurrence(start, end, element));
        }
    }

    NavigableMap<Integer, Occurrence> occurrencesOf(URI file) {
        return occurrences.getOrDefault(file, new TreeMap<>());
    }

    /**
     * Назначает новые имена всем элементам, кроме закреплённых. Элементы одной группы
     * получают одинаковое имя. Порядок обхода фиксирован, поэтому результат повторяем.
     */
    Map<Element, String> assignNames(NameGenerator generator) {
        Set<Element> pinnedRoots = new HashSet<>();
        for (Element element : pinned) {
            if (isDeclared(element)) {
                pinnedRoots.add(find(element));
            }
        }
        Map<Element, String> namesByRoot = new HashMap<>();
        Map<Element, String> result = new LinkedHashMap<>();
        for (Element element : parent.keySet()) {
            Element root = find(element);
            if (!pinnedRoots.contains(root)) {
                String name = namesByRoot.computeIfAbsent(root, key -> generator.next(isType(key)));
                result.put(element, name);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static boolean isType(Element element) {
        return element.getKind().isClass() || element.getKind().isInterface();
    }
}
