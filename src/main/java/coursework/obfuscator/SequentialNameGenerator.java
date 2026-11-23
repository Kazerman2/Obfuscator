package coursework.obfuscator;

import javax.lang.model.SourceVersion;
import java.util.Set;

/**
 * Последовательные имена: a, b, ..., z, aa, ab, ... Для типов используются заглавные буквы.
 */
public final class SequentialNameGenerator implements NameGenerator {

    private static final int ALPHABET_SIZE = 26;

    private final Set<String> reserved;
    private int typeCounter;
    private int memberCounter;

    public SequentialNameGenerator(Set<String> reserved) {
        this.reserved = reserved;
    }

    @Override
    public String next(boolean forType) {
        while (true) {
            int index = forType ? typeCounter++ : memberCounter++;
            String name = toLetters(index, forType);
            if (!reserved.contains(name) && !SourceVersion.isKeyword(name)) {
                return name;
            }
        }
    }

    // Нумерация без нуля: 0 -> a, 25 -> z, 26 -> aa
    static String toLetters(int index, boolean upperCase) {
        char base = upperCase ? 'A' : 'a';
        StringBuilder builder = new StringBuilder();
        int number = index;
        do {
            builder.append((char) (base + number % ALPHABET_SIZE));
            number = number / ALPHABET_SIZE - 1;
        } while (number >= 0);
        return builder.reverse().toString();
    }
}
