package io.github.sheikah45.fx2j.compiler;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * What a compilation by the {@link Fx2jIncrementalCompiler} changed in the output directories, so a build tool that
 * compiles the generated sources itself only has to recompile what changed.
 *
 * @param fullCompilation    whether every fxml file was compiled
 * @param writtenSourceFiles the source files written by this compilation, including the Fx2jBuilderFinder and, when
 *                           one is generated, the module-info
 * @param removedClassNames  the binary names of the generated classes whose sources no longer exist
 * @param modular            whether a module-info was generated
 */
public record Fx2jCompileResult(boolean fullCompilation, List<Path> writtenSourceFiles, Set<String> removedClassNames,
                                boolean modular) {
    /**
     * Creates the result, copying the collections.
     */
    public Fx2jCompileResult {
        writtenSourceFiles = List.copyOf(writtenSourceFiles);
        removedClassNames = Set.copyOf(removedClassNames);
    }
}
