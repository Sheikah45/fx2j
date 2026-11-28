package io.github.sheikah45.fx2j.maven.plugin;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.jspecify.annotations.Nullable;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Compiles the generated builder sources into the builder class directory.
 */
final class BuilderJavaCompiler {

    private final Log log;

    BuilderJavaCompiler(Log log) {
        this.log = log;
    }

    /**
     * @param sourceFiles     the source files to compile
     * @param dependencies    the class or module path to compile against
     * @param sourceRoot      the root directory of a module's sources, which is compiled as a whole with the
     *                        dependencies as module path, or null to only compile the given sources on the classpath
     * @param outputDirectory the directory to write the classes to
     * @param release         the Java release to compile for, or null to use the release of the JDK
     */
    void compile(Collection<Path> sourceFiles, List<Path> dependencies, @Nullable Path sourceRoot, Path outputDirectory,
                 @Nullable String release) throws MojoExecutionException, MojoFailureException {
        if (sourceFiles.isEmpty()) {
            return;
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new MojoExecutionException("No Java compiler found. The fx2j plugin has to run on a JDK");
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        boolean success;
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ROOT,
                                                                                   StandardCharsets.UTF_8)) {
            fileManager.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(outputDirectory));
            boolean modular = sourceRoot != null;
            fileManager.setLocationFromPaths(modular ? StandardLocation.MODULE_PATH : StandardLocation.CLASS_PATH,
                                             dependencies);
            // javac requires the sources of a module on the source path. Without a module only the given sources are
            // compiled, and the unchanged builders are only available as classes.
            fileManager.setLocationFromPaths(StandardLocation.SOURCE_PATH,
                                             sourceRoot != null ? List.of(sourceRoot) : List.of());

            List<String> options = new ArrayList<>(List.of("-proc:none", "-encoding", "UTF-8"));
            if (release != null && !release.isBlank()) {
                options.addAll(List.of("--release", release));
            }

            Iterable<? extends JavaFileObject> compilationUnits = fileManager.getJavaFileObjectsFromPaths(sourceFiles);
            success = Boolean.TRUE.equals(
                    compiler.getTask(null, fileManager, diagnostics, options, null, compilationUnits).call());
        } catch (IOException exception) {
            throw new MojoExecutionException("Unable to compile the fx2j builders", exception);
        }

        StringBuilder errors = new StringBuilder();
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            String message = diagnostic.toString();
            switch (diagnostic.getKind()) {
                case ERROR -> {
                    log.error(message);
                    errors.append(System.lineSeparator()).append(message);
                }
                case WARNING, MANDATORY_WARNING -> log.warn(message);
                default -> log.debug(message);
            }
        }

        if (!success) {
            throw new MojoFailureException("Unable to compile the fx2j builders:" + errors);
        }
        log.info("Compiled %d fx2j source files".formatted(sourceFiles.size()));
    }
}
