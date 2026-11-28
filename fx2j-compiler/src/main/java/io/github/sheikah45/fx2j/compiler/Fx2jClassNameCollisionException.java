package io.github.sheikah45.fx2j.compiler;

/**
 * Thrown when several fxml files would generate a builder with the same class name.
 */
public class Fx2jClassNameCollisionException extends Fx2jCompilationException {

    public Fx2jClassNameCollisionException(String message) {
        super(message);
    }
}
