package coursework.obfuscator;

/**
 * Ошибка обфускации: некорректные входные данные или невозможность безопасно переименовать код.
 */
public class ObfuscationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ObfuscationException(String message) {
        super(message);
    }

    public ObfuscationException(String message, Throwable cause) {
        super(message, cause);
    }
}
