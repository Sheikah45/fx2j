package io.github.sheikah45.fx2j.compiler;

import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Decides which fxml files builders are generated for, from glob patterns matched against the path relative to the
 * fxml resource directory. The other fxml files are still relevant, since compiled files can include them through
 * fx:include.
 */
public final class FxmlFileSelector {

    private final Set<PathMatcher> includes;
    private final Set<PathMatcher> excludes;

    /**
     * Creates a selector from glob patterns.
     *
     * @param includes the patterns of the fxml files to compile. All fxml files are compiled when it is empty
     * @param excludes the patterns of the fxml files not to compile
     */
    public FxmlFileSelector(Set<String> includes, Set<String> excludes) {
        this.includes = convertToGlobPathMatchers(includes);
        this.excludes = convertToGlobPathMatchers(excludes);
    }

    private static Set<PathMatcher> convertToGlobPathMatchers(Set<String> patterns) {
        FileSystem fileSystem = FileSystems.getDefault();
        return patterns.stream()
                       .map(pattern -> "glob:" + pattern)
                       .map(fileSystem::getPathMatcher)
                       .collect(Collectors.toSet());
    }

    /**
     * Returns whether the path is an fxml file, whether a builder is generated for it or not.
     *
     * @param relativePath a path relative to the fxml resource directory
     * @return whether the path is an fxml file
     */
    public boolean isFxmlFile(String relativePath) {
        return relativePath.endsWith(".fxml");
    }

    /**
     * Returns whether a builder is generated for the fxml file: it matches an include pattern, or there are none, and
     * matches no exclude pattern.
     *
     * @param relativePath the path of an fxml file relative to the fxml resource directory
     * @return whether a builder is generated for the fxml file
     */
    public boolean isCompiled(String relativePath) {
        Path path = Path.of(relativePath);
        return (includes.isEmpty() || matchesAny(path, includes)) && !matchesAny(path, excludes);
    }

    private static boolean matchesAny(Path path, Set<PathMatcher> matchers) {
        return matchers.stream().anyMatch(matcher -> matcher.matches(path));
    }
}
