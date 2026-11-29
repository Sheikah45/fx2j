package io.github.sheikah45.fx2j.parser;

/**
 * Thrown when an fxml file cannot be read or does not follow the fxml structure.
 */
public class ParseException extends RuntimeException {
    /**
     * Creates the exception.
     *
     * @param message what is wrong with the fxml file
     */
    public ParseException(String message) {
        super(message);
    }

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the fxml file
     * @param cause   the underlying failure
     */
    public ParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
