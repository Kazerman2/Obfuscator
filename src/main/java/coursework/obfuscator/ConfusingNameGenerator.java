package coursework.obfuscator;

import javax.lang.model.SourceVersion;
import java.util.Set;

/**
 * Запутанные имена из букв I и l, например IlIl и lIIl. Один счётчик на все виды имён.
 */
public final class ConfusingNameGenerator implements NameGenerator {

    private static final int START_LENGTH = 4;

    private final Set<String> reserved;
    private int length = START_LENGTH;
    private long counter;

    public ConfusingNameGenerator(Set<String> reserved) {
        this.reserved = reserved;
    }

    @Override
    public String next(boolean forType) {
        while (true) {
            String name = encode(counter, length);
            counter++;
            if (counter == (1L << length)) {
                counter = 0;
                length++;
            }
            if (!reserved.contains(name) && !SourceVersion.isKeyword(name)) {
                return name;
            }
        }
    }

    // Двоичная запись числа: 0 -> I, 1 -> l
    private static String encode(long value, int length) {
        StringBuilder builder = new StringBuilder();
        for (int i = length - 1; i >= 0; i--) {
            builder.append(((value >> i) & 1) == 0 ? 'I' : 'l');
        }
        return builder.toString();
    }
}
