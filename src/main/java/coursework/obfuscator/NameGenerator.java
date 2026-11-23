package coursework.obfuscator;

/**
 * Источник новых имён. Каждое имя возвращается один раз за время жизни генератора.
 */
public interface NameGenerator {

    /**
     * Возвращает следующее свободное имя.
     *
     * @param forType true, если имя нужно для класса, интерфейса или перечисления
     */
    String next(boolean forType);
}
