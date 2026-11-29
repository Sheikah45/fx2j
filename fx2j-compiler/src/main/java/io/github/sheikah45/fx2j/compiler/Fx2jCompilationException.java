package io.github.sheikah45.fx2j.compiler;

/**
 * Thrown when a compilation fails. The outputs are left as they were, so the next compilation can still be
 * incremental.
 */
public class Fx2jCompilationException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message why the compilation failed
     */
    public Fx2jCompilationException(String message) {
        super(message);
    }

    /**
     * Creates the exception.
     *
     * @param message why the compilation failed
     * @param cause   the exception the compilation failed with
     */
    public Fx2jCompilationException(String message, Throwable cause) {
        super(message, cause);
    }
}
