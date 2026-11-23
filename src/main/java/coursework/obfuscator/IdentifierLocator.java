package coursework.obfuscator;

/**
 * Поиск идентификатора в тексте с пропуском комментариев и литералов.
 */
final class IdentifierLocator {

    private static final String TEXT_BLOCK = "\"\"\"";

    private IdentifierLocator() {
    }

    /**
     * Возвращает позицию первого вхождения идентификатора name, начиная с from, или -1.
     */
    static int find(String text, String name, int from) {
        int length = text.length();
        int i = Math.max(from, 0);
        while (i < length) {
            char c = text.charAt(i);
            if (text.startsWith("//", i)) {
                int lineEnd = text.indexOf('\n', i);
                i = lineEnd < 0 ? length : lineEnd + 1;
            } else if (text.startsWith("/*", i)) {
                int commentEnd = text.indexOf("*/", i + 2);
                i = commentEnd < 0 ? length : commentEnd + 2;
            } else if (text.startsWith(TEXT_BLOCK, i)) {
                i = skipTextBlock(text, i + TEXT_BLOCK.length());
            } else if (c == '"' || c == '\'') {
                i = skipQuoted(text, i + 1, c);
            } else if (Character.isJavaIdentifierStart(c)) {
                int wordEnd = i + 1;
                while (wordEnd < length && Character.isJavaIdentifierPart(text.charAt(wordEnd))) {
                    wordEnd++;
                }
                if (wordEnd - i == name.length() && text.startsWith(name, i)) {
                    return i;
                }
                i = wordEnd;
            } else {
                i++;
            }
        }
        return -1;
    }

    // Строковый или символьный литерал: возвращает позицию после закрывающей кавычки
    private static int skipQuoted(String text, int from, char quote) {
        int i = from;
        while (i < text.length() && text.charAt(i) != quote) {
            i += text.charAt(i) == '\\' ? 2 : 1;
        }
        return i + 1;
    }

    // Текстовый блок: возвращает позицию после закрывающих кавычек
    private static int skipTextBlock(String text, int from) {
        int i = from;
        while (i < text.length() && !text.startsWith(TEXT_BLOCK, i)) {
            i += text.charAt(i) == '\\' ? 2 : 1;
        }
        return i + TEXT_BLOCK.length();
    }
}
