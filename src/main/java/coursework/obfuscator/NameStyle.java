package coursework.obfuscator;

import java.util.Set;

/**
 * Стиль генерации новых имён.
 */
public enum NameStyle {

    SEQUENTIAL("Последовательные (a, b, c...)") {
        @Override
        public NameGenerator create(Set<String> reserved) {
            return new SequentialNameGenerator(reserved);
        }
    },

    CONFUSING("Запутанные (IlIl, lIIl...)") {
        @Override
        public NameGenerator create(Set<String> reserved) {
            return new ConfusingNameGenerator(reserved);
        }
    };

    private final String title;

    NameStyle(String title) {
        this.title = title;
    }

    /**
     * Создаёт генератор, который не вернёт ни одного имени из reserved.
     */
    public abstract NameGenerator create(Set<String> reserved);

    @Override
    public String toString() {
        return title;
    }
}
