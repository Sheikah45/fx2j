package io.github.sheikah45.fx2j.gradle.plugin.exception;

import org.gradle.api.GradleException;

/**
 * Thrown when the fx2j compilation fails, for example because an fxml file failed to compile and strict is set.
 */
public class CompilationException extends GradleException {

    /**
     * Creates the exception.
     *
     * @param message why the compilation failed
     * @param cause   the exception the compilation failed with
     */
    public CompilationException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates the exception.
     *
     * @param message why the compilation failed
     */
    public CompilationException(String message) {
        super(message);
    }

}
