package io.github.sheikah45.fx2j.gradle.plugin.exception;

import org.gradle.api.GradleException;

/**
 * Thrown when several fxml files would generate a builder with the same class name.
 */
public class ClassNameCollisionException extends GradleException {

    /**
     * Creates the exception.
     *
     * @param message the fxml files and the class names they resolve to
     */
    public ClassNameCollisionException(String message) {
        super(message);
    }

}
