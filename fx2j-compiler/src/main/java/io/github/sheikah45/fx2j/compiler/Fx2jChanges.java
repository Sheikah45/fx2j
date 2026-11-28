package io.github.sheikah45.fx2j.compiler;

import java.nio.file.Path;
import java.util.Set;

/**
 * What changed since the previous compilation, as determined by the build tool.
 */
public sealed interface Fx2jChanges {

    /**
     * Every fxml file has to be compiled.
     *
     * @param reason why, for the log output. Null when the build tool already explained it
     */
    record Full(String reason) implements Fx2jChanges {}

    /**
     * Only the fxml files affected by these changes have to be compiled.
     *
     * @param changedFxmlFiles the fxml files in the fxml resource directory that were added, modified or removed,
     *                         whether they are compiled or only included by compiled files
     * @param changedClasses   the binary names of the classes in classpath directories that were added, modified or
     *                         removed. Any change to a classpath jar, to the classpath entries or to a module descriptor
     *                         has to be reported as a {@link Full} change instead
     */
    record Incremental(Set<Path> changedFxmlFiles, Set<String> changedClasses) implements Fx2jChanges {
        public Incremental {
            changedFxmlFiles = Set.copyOf(changedFxmlFiles);
            changedClasses = Set.copyOf(changedClasses);
        }

        public boolean isEmpty() {
            return changedFxmlFiles.isEmpty() && changedClasses.isEmpty();
        }
    }
}
