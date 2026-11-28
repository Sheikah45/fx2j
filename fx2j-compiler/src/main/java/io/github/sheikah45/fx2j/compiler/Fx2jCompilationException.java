package io.github.sheikah45.fx2j.compiler;

/**
 * Thrown when a compilation fails. The outputs are left as they were, so the next compilation can still be
 * incremental.
 */
public class Fx2jCompilationException extends RuntimeException {

    public Fx2jCompilationException(String message) {
        super(message);
    }

    public Fx2jCompilationException(String message, Throwable cause) {
        super(message, cause);
    }
}
