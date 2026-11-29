package io.github.sheikah45.fx2j.gradle.plugin;

import io.github.sheikah45.fx2j.compiler.Fx2jChanges;
import io.github.sheikah45.fx2j.compiler.Fx2jClassNameCollisionException;
import io.github.sheikah45.fx2j.compiler.Fx2jCompilationException;
import io.github.sheikah45.fx2j.compiler.Fx2jCompileRequest;
import io.github.sheikah45.fx2j.compiler.Fx2jIncrementalCompiler;
import io.github.sheikah45.fx2j.compiler.Fx2jLogger;
import io.github.sheikah45.fx2j.compiler.FxmlFileSelector;
import io.github.sheikah45.fx2j.gradle.plugin.exception.ClassNameCollisionException;
import io.github.sheikah45.fx2j.gradle.plugin.exception.CompilationException;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.file.FileType;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.Provider;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.CompileClasspath;
import org.gradle.api.tasks.IgnoreEmptyDirectories;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.LocalState;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SkipWhenEmpty;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.ChangeType;
import org.gradle.work.FileChange;
import org.gradle.work.Incremental;
import org.gradle.work.InputChanges;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Generates a builder class for every fxml file, plus the Fx2jBuilderFinder, ServiceProvider file and module-info
 * that tie them together.
 * <p>
 * The task is incremental. It reprocesses the changed fxml files, the files that include them through fx:include, and
 * the files that depend on classes in classpath directories whose API changed, then regenerates the shared files from
 * what it recorded about the unchanged builders. Any other change (jars or entries on the classpath, settings or
 * outputs) recompiles every fxml file.
 */
@CacheableTask
public abstract class CompileFx2jTask extends DefaultTask {

    private static final Logger LOGGER = LoggerFactory.getLogger(CompileFx2jTask.class);

    /**
     * Creates the task, which selects the fxml files from {@link #getFxmlResourceDirectory()} using
     * {@link #getIncludes()} and {@link #getExcludes()}.
     */
    public CompileFx2jTask() {
        getFxmlFiles().from(fxmlFileTree(true));
        getIncludableFxmlFiles().from(fxmlFileTree(false));
        getForceFullCompile().convention(false);
    }

    /**
     * The fxml files to generate builders for: the fxml files in {@link #getFxmlResourceDirectory()} selected by
     * {@link #getIncludes()} and {@link #getExcludes()}. {@link SkipWhenEmpty} also makes the property incremental.
     *
     * @return the fxml files to generate builders for
     */
    @InputFiles
    @SkipWhenEmpty
    @IgnoreEmptyDirectories
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getFxmlFiles();

    /**
     * The fxml files that builders are not generated for. They are still inputs, because the compiled fxml files can
     * read them through fx:include.
     *
     * @return the fxml files that builders are not generated for
     */
    @InputFiles
    @Incremental
    @IgnoreEmptyDirectories
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getIncludableFxmlFiles();

    /**
     * Whether every fxml file is recompiled whenever the task runs, instead of only the fxml files affected by a
     * change. It does not change what is generated, so it is not an input and changing it does not make the task run.
     * Use {@code --rerun} to recompile everything once.
     *
     * @return whether every fxml file is always recompiled
     */
    @Internal
    public abstract Property<Boolean> getForceFullCompile();

    /**
     * Generates the builders, only reprocessing the fxml files affected by the changes Gradle reports when possible.
     *
     * @param inputChanges the changes to the inputs since the previous execution
     * @throws IOException                 if the outputs cannot be written
     * @throws ClassNameCollisionException if several fxml files would generate a builder with the same class name
     * @throws CompilationException        if the compilation fails
     */
    @TaskAction
    public void compileFxml(InputChanges inputChanges) throws IOException {
        List<File> classpathRoots = List.copyOf(getClassPathFiles().getFiles());
        Fx2jIncrementalCompiler compiler = new Fx2jIncrementalCompiler(
                getSourceOutputDirectory().get().getAsFile().toPath(),
                getGeneratedResourceDirectory().get().getAsFile().toPath(),
                getIncrementalStateFile().get().getAsFile().toPath(),
                getFxmlBuilderPackage().get(),
                getStrict().get(),
                getModularizeIfPossible().get(),
                new GradleFx2jLogger());
        Fx2jCompileRequest request = new Fx2jCompileRequest(
                getFxmlResourceDirectory().get().getAsFile().toPath(),
                getFxmlFiles().getFiles().stream().map(File::toPath).toList(),
                classpathRoots.stream().map(File::toPath).toList());

        try {
            compiler.compile(request, determineChanges(inputChanges, classpathRoots));
        } catch (Fx2jClassNameCollisionException exception) {
            throw new ClassNameCollisionException(
                    Objects.requireNonNullElse(exception.getMessage(), "fx2j builder class names collide"));
        } catch (Fx2jCompilationException exception) {
            String message = Objects.requireNonNullElse(exception.getMessage(), "fx2j compilation failed");
            Throwable cause = exception.getCause();
            throw cause == null ? new CompilationException(message) : new CompilationException(message, cause);
        }
    }

    /**
     * Classpath used to resolve the types referenced from the fxml files. Changes to classes in directories only
     * reprocess the fxml files that depend on them, any other change reprocesses every fxml file.
     *
     * @return the classpath of the fxml files
     */
    @CompileClasspath
    @Incremental
    public abstract ConfigurableFileCollection getClassPathFiles();

    /**
     * The directory the builder sources, the Fx2jBuilderFinder and the module-info are generated into. It is owned by
     * the task, which deletes anything else in it.
     *
     * @return the directory the sources are generated into
     */
    @OutputDirectory
    public abstract DirectoryProperty getSourceOutputDirectory();

    /**
     * The directory the ServiceProvider file is generated into. It is owned by the task, which deletes anything else
     * in it.
     *
     * @return the directory the resources are generated into
     */
    @OutputDirectory
    public abstract DirectoryProperty getGeneratedResourceDirectory();

    /**
     * Records what the previous execution produced so the next execution can be incremental. Gradle deletes it when
     * the outputs are loaded from the build cache, in which case the next execution compiles every fxml file.
     *
     * @return the file the incremental state is recorded in
     */
    @LocalState
    public abstract RegularFileProperty getIncrementalStateFile();

    /**
     * The root package of the generated builders. The Fx2jBuilderFinder is generated in it and it is the name of the
     * generated module.
     *
     * @return the root package of the builders
     */
    @Input
    public abstract Property<String> getFxmlBuilderPackage();

    /**
     * Whether fxml files that fail to compile fail the task. Otherwise they are skipped with a warning. It also fails
     * the task when the classpath cannot be loaded as modules.
     *
     * @return whether the compilation is strict
     */
    @Input
    public abstract Property<Boolean> getStrict();

    /**
     * Whether to generate a module-info for the builders when the classpath contains modules.
     *
     * @return whether the builders are modularized when possible
     */
    @Input
    public abstract Property<Boolean> getModularizeIfPossible();

    /**
     * Root directory the fxml files are located in. Paths relative to this directory determine the generated
     * builder class names.
     *
     * @return the directory the fxml files are in
     */
    @Internal
    public abstract DirectoryProperty getFxmlResourceDirectory();

    private Fx2jChanges determineChanges(InputChanges inputChanges, List<File> classpathRoots) {
        if (getForceFullCompile().get()) {
            return new Fx2jChanges.Full("A full compilation is forced");
        }

        if (!inputChanges.isIncremental()) {
            // Gradle logs why
            return new Fx2jChanges.Full("");
        }

        Set<String> changedClasses = new HashSet<>();
        for (FileChange change : inputChanges.getFileChanges(getClassPathFiles())) {
            if (change.getFileType() == FileType.DIRECTORY) {
                continue;
            }

            if (classpathRoots.contains(change.getFile())) {
                return new Fx2jChanges.Full("Classpath entry %s changed".formatted(change.getFile()));
            }

            // Gradle only reports the class files whose ABI changed, since the classpath is a CompileClasspath
            String normalizedPath = change.getNormalizedPath().replace('\\', '/');
            if (!normalizedPath.endsWith(".class")) {
                continue;
            }

            String className = normalizedPath.substring(0, normalizedPath.length() - ".class".length())
                                             .replace('/', '.');
            if (className.equals("module-info") || className.endsWith(".module-info")) {
                return new Fx2jChanges.Full("Module descriptor %s changed".formatted(change.getFile()));
            }

            changedClasses.add(className);
        }

        Set<Path> changedFxmlFiles = new HashSet<>();
        addChangedFiles(inputChanges, getFxmlFiles(), changedFxmlFiles);
        addChangedFiles(inputChanges, getIncludableFxmlFiles(), changedFxmlFiles);
        return new Fx2jChanges.Incremental(changedFxmlFiles, changedClasses);
    }

    /**
     * Glob patterns of the fxml files not to generate builders for, relative to
     * {@link #getFxmlResourceDirectory()}.
     *
     * @return the patterns of the fxml files not to compile
     */
    @Input
    public abstract SetProperty<String> getExcludes();

    private static void addChangedFiles(InputChanges inputChanges, ConfigurableFileCollection files,
                                        Set<Path> changedFiles) {
        for (FileChange change : inputChanges.getFileChanges(files)) {
            if (change.getFileType() == FileType.FILE || change.getChangeType() == ChangeType.REMOVED) {
                changedFiles.add(change.getFile().toPath());
            }
        }
    }

    private Provider<FileTree> fxmlFileTree(boolean compiled) {
        Provider<FxmlFileSelector> selector = getIncludes().zip(getExcludes(), FxmlFileSelector::new);
        return getFxmlResourceDirectory().zip(selector, (directory, fileSelector) -> directory.getAsFileTree().matching(
                patterns -> patterns.include(element -> {
                    if (element.isDirectory()) {
                        return true;
                    }

                    String relativePath = element.getRelativePath().getPathString();
                    return fileSelector.isFxmlFile(relativePath) && fileSelector.isCompiled(relativePath) == compiled;
                })));
    }

    /**
     * Glob patterns of the fxml files to generate builders for, relative to {@link #getFxmlResourceDirectory()}.
     * Builders are generated for all fxml files when it is empty.
     *
     * @return the patterns of the fxml files to compile
     */
    @Input
    public abstract SetProperty<String> getIncludes();

    @NullMarked
    private static final class GradleFx2jLogger implements Fx2jLogger {
        @Override
        public void debug(String message) {
            LOGGER.debug(message);
        }

        @Override
        public void debug(String message, Throwable throwable) {
            LOGGER.debug(message, throwable);
        }

        @Override
        public void info(String message) {
            LOGGER.info(message);
        }

        @Override
        public void info(String message, Throwable throwable) {
            LOGGER.info(message, throwable);
        }

        @Override
        public void warn(String message) {
            LOGGER.warn(message);
        }
    }
}
