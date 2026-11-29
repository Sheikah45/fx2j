package io.github.sheikah45.fx2j.processor;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * The information about a generated builder that the {@link Fx2jProcessor} needs to generate the
 * Fx2jBuilderFinder, ServiceProvider file and module-info.java. It allows these files to be generated without
 * reprocessing every fxml file.
 *
 * @param relativeFilePath   the path of the fxml file relative to the resource root. The builder finder returns the
 *                           builder for locations whose path ends with it
 * @param canonicalClassName the canonical class name of the generated builder
 * @param requiredModules    the modules the generated builder requires
 */
public record FxmlBuilderInfo(Path relativeFilePath, String canonicalClassName, Set<String> requiredModules) {
    /**
     * Copies the required modules, so the record is immutable.
     *
     * @throws NullPointerException if the relative file path, canonical class name or required modules are null
     */
    public FxmlBuilderInfo {
        Objects.requireNonNull(relativeFilePath, "relativeFilePath must not be null");
        Objects.requireNonNull(canonicalClassName, "canonicalClassName must not be null");
        requiredModules = Set.copyOf(requiredModules);
    }
}
