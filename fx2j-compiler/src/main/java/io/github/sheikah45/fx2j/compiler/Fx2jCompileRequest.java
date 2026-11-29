package io.github.sheikah45.fx2j.compiler;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * What a single compilation by the {@link Fx2jIncrementalCompiler} compiles.
 *
 * @param fxmlResourceDirectory the directory the fxml files are in. Paths relative to it determine the builder names
 * @param fxmlFiles             the fxml files to generate builders for
 * @param classpath             the classpath used to resolve the types referenced from the fxml files, in order
 */
public record Fx2jCompileRequest(Path fxmlResourceDirectory, Collection<Path> fxmlFiles, List<Path> classpath) {
    /**
     * Creates the request, copying the collections.
     *
     * @throws NullPointerException if {@code fxmlResourceDirectory} is null
     */
    public Fx2jCompileRequest {
        Objects.requireNonNull(fxmlResourceDirectory, "fxmlResourceDirectory must not be null");
        fxmlFiles = List.copyOf(fxmlFiles);
        classpath = List.copyOf(classpath);
    }
}
