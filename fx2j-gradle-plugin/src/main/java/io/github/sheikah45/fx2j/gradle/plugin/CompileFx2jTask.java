package io.github.sheikah45.fx2j.gradle.plugin;

import io.github.sheikah45.fx2j.gradle.plugin.IncrementalState.CompiledFxml;
import io.github.sheikah45.fx2j.gradle.plugin.exception.ClassNameCollisionException;
import io.github.sheikah45.fx2j.gradle.plugin.exception.CompilationException;
import io.github.sheikah45.fx2j.processor.Fx2jProcessor;
import io.github.sheikah45.fx2j.processor.FxmlBuilderInfo;
import io.github.sheikah45.fx2j.processor.FxmlProcessor;
import io.github.sheikah45.fx2j.processor.ProcessorException;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.file.FileTreeElement;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.lang.module.Configuration;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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

    public CompileFx2jTask() {
        getFxmlFiles().from(fxmlFileTree(true));
        getIncludableFxmlFiles().from(fxmlFileTree(false));
        getForceFullCompile().convention(false);
    }

    /**
     * The fxml files to generate builders for: the fxml files in {@link #getFxmlResourceDirectory()} selected by
     * {@link #getIncludes()} and {@link #getExcludes()}. {@link SkipWhenEmpty} also makes the property incremental.
     */
    @InputFiles
    @SkipWhenEmpty
    @IgnoreEmptyDirectories
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getFxmlFiles();

    private Provider<FileTree> fxmlFileTree(boolean compiled) {
        Provider<FxmlFileFilter> filter = getIncludes().zip(getExcludes(), FxmlFileFilter::of);
        return getFxmlResourceDirectory().zip(filter, (directory, fileFilter) -> directory.getAsFileTree().matching(
                patterns -> patterns.include(
                        element -> element.isDirectory() || fileFilter.matches(element, compiled))));
    }

    /**
     * The fxml files that builders are not generated for. They are still inputs, because the compiled fxml files can
     * read them through fx:include.
     */
    @InputFiles
    @Incremental
    @IgnoreEmptyDirectories
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getIncludableFxmlFiles();

    @Input
    public abstract SetProperty<String> getExcludes();

    /**
     * Root directory the fxml files are located in. Paths relative to this directory determine the generated
     * builder class names.
     */
    @Internal
    public abstract DirectoryProperty getFxmlResourceDirectory();

    /**
     * Whether every fxml file is recompiled whenever the task runs, instead of only the fxml files affected by a
     * change. It does not change what is generated, so it is not an input and changing it does not make the task run.
     * Use {@code --rerun} to recompile everything once.
     */
    @Internal
    public abstract Property<Boolean> getForceFullCompile();

    private static Path toRealPath(Path path) {
        Path absolutePath = path.toAbsolutePath().normalize();
        try {
            return Files.exists(absolutePath) ? absolutePath.toRealPath() : absolutePath;
        } catch (IOException exception) {
            return absolutePath;
        }
    }

    /**
     * Records what the previous execution produced so the next execution can be incremental. Gradle deletes it when
     * the outputs are loaded from the build cache, in which case the next execution compiles every fxml file.
     */
    @LocalState
    public abstract RegularFileProperty getIncrementalStateFile();

    /**
     * Classpath used to resolve the types referenced from the fxml files. Changes to classes in directories only
     * reprocess the fxml files that depend on them, any other change reprocesses every fxml file.
     */
    @CompileClasspath
    @Incremental
    public abstract ConfigurableFileCollection getClassPathFiles();

    private static IncrementalState readPreviousState(InputChanges inputChanges, Path stateFile, Path fxmlRoot,
                                                      List<String> classpathRootPaths) {
        if (!inputChanges.isIncremental()) {
            return null;
        }

        IncrementalState previousState = IncrementalState.read(stateFile);
        if (previousState == null) {
            LOGGER.info("No usable incremental state found, compiling all fxml files");
            return null;
        }

        if (!previousState.fxmlRoot().equals(fxmlRoot.toString())) {
            LOGGER.info("The fxml resource directory changed, compiling all fxml files");
            return null;
        }

        if (!previousState.classpathRoots().equals(classpathRootPaths)) {
            LOGGER.info("The classpath entries changed, compiling all fxml files");
            return null;
        }

        return previousState;
    }

    @OutputDirectory
    public abstract DirectoryProperty getSourceOutputDirectory();

    @Input
    public abstract Property<String> getFxmlBuilderPackage();

    @Input
    public abstract Property<Boolean> getStrict();

    @Input
    public abstract Property<Boolean> getModularizeIfPossible();

    @TaskAction
    public void compileFxml(InputChanges inputChanges) throws IOException {
        Path sourcePath = getSourceOutputDirectory().get().getAsFile().toPath();
        Files.createDirectories(sourcePath);
        Path resourceDirectory = getGeneratedResourceDirectory().get().getAsFile().toPath();
        Files.createDirectories(resourceDirectory);
        Path fxmlResourceDirectory = getFxmlResourceDirectory().get().getAsFile().toPath();
        Path fxmlRoot = toRealPath(fxmlResourceDirectory);
        Path stateFile = getIncrementalStateFile().get().getAsFile().toPath();

        List<File> classpathRoots = List.copyOf(getClassPathFiles().getFiles());
        List<String> classpathRootPaths = classpathRoots.stream().map(File::getAbsolutePath).toList();

        boolean forceFullCompile = getForceFullCompile().get();
        if (forceFullCompile) {
            LOGGER.info("A full compilation is forced, compiling all fxml files");
        }
        IncrementalState previousState = forceFullCompile ?
                                         null :
                                         readPreviousState(inputChanges, stateFile, fxmlRoot, classpathRootPaths);

        Map<String, File> fxmlFiles = new LinkedHashMap<>();
        for (File file : getFxmlFiles().getFiles()) {
            fxmlFiles.put(toKey(fxmlRoot, file.toPath()), file);
        }

        Set<String> keysToProcess = fxmlFiles.keySet();
        if (previousState != null) {
            Set<String> changedClasses = findChangedClasses(inputChanges, classpathRoots);
            if (changedClasses == null) {
                previousState = null;
            } else {
                keysToProcess = findKeysToProcess(inputChanges, previousState, fxmlRoot, fxmlFiles.keySet(),
                                                  changedClasses);
            }
        }

        boolean strict = getStrict().get();
        String rootPackage = getFxmlBuilderPackage().get();
        boolean modular = previousState == null ? getModularizeIfPossible().get() : previousState.modular();
        Map<String, CompiledFxml> newlyCompiled = new LinkedHashMap<>();
        Set<String> failed = new LinkedHashSet<>();
        List<FxmlProcessor> processors = new ArrayList<>();

        // Everything that can fail the task happens before the outputs are touched. When a failed execution leaves the
        // outputs unchanged, Gradle discards it and compares the next execution with the last successful one, so the
        // next execution stays incremental and the state file still describes the outputs.
        CompilationClassLoader classLoader = null;
        try {
            if (!keysToProcess.isEmpty()) {
                classLoader = CompilationClassLoader.create(getClassPathFiles().getFiles(),
                                                            getModularizeIfPossible().get(), strict);
                modular = classLoader.modular();
                if (previousState != null && previousState.modular() != modular) {
                    // The required modules recorded for the unchanged builders depend on the class loader
                    LOGGER.info("Modularization changed since the previous execution, compiling all fxml files");
                    previousState = null;
                    keysToProcess = fxmlFiles.keySet();
                }
            }

            if (previousState == null) {
                LOGGER.info("Compiling all {} fxml files", fxmlFiles.size());
            } else {
                LOGGER.info("Compiling {} out of {} fxml files incrementally", keysToProcess.size(),
                            fxmlFiles.size());
            }

            ClassDependencyCollector dependencyCollector = new ClassDependencyCollector(
                    classpathRoots.stream().filter(File::isDirectory).map(File::toPath).toList());
            for (String key : keysToProcess) {
                File file = fxmlFiles.get(key);
                try {
                    FxmlProcessor processor = new FxmlProcessor(file.toPath(), fxmlResourceDirectory, rootPackage,
                                                                classLoader.loader());
                    processors.add(processor);
                    Set<String> includes = processor.getIncludedFiles()
                                                    .stream()
                                                    .map(includedFile -> toKey(fxmlRoot, includedFile))
                                                    .collect(Collectors.toSet());
                    // Collected while the class loader is open, since reflecting on the classes can load more classes
                    Set<String> classDependencies = dependencyCollector.collect(processor.getReferencedClasses(),
                                                                                processor.getLookedUpClassNames());
                    newlyCompiled.put(key, new CompiledFxml(processor.getCanonicalClassName(),
                                                            processor.getRequiredModules(), includes,
                                                            classDependencies));

                    LOGGER.debug("Compiled {}", file);
                } catch (Exception exception) {
                    failed.add(key);
                    LOGGER.warn("Failed to compile `%s` due to %s".formatted(file, exception.getMessage()));
                    if (exception instanceof ProcessorException processorException) {
                        LOGGER.info("Failed node: \n {}", processorException.getNode());
                        LOGGER.debug("Caused by:", processorException.getCause());
                    } else {
                        LOGGER.debug("Caused by:", exception);
                    }
                }
            }
        } finally {
            if (classLoader != null) {
                classLoader.close();
            }
        }

        LOGGER.info("{} out of {} files compiled", keysToProcess.size() - failed.size(), keysToProcess.size());

        if (strict && !failed.isEmpty()) {
            throw new CompilationException(
                    "Some files failed to be compiled and the strict option is selected. See the log output for more details");
        }

        // The builders from earlier executions that are still valid, followed by the ones compiled now
        Map<String, CompiledFxml> compiled = new LinkedHashMap<>();
        if (previousState != null) {
            for (Map.Entry<String, CompiledFxml> entry : previousState.compiled().entrySet()) {
                if (fxmlFiles.containsKey(entry.getKey()) && !keysToProcess.contains(entry.getKey())) {
                    compiled.put(entry.getKey(), entry.getValue());
                }
            }
        }
        compiled.putAll(newlyCompiled);
        checkClassNameCollisions(compiled);

        // From here on the outputs change. Without a state file a failure from now on leads to a full recompilation.
        Files.deleteIfExists(stateFile);

        if (previousState == null) {
            deleteContents(sourcePath);
            deleteContents(resourceDirectory);
        } else {
            for (Map.Entry<String, CompiledFxml> entry : previousState.compiled().entrySet()) {
                if (!compiled.containsKey(entry.getKey()) || newlyCompiled.containsKey(entry.getKey())) {
                    Files.deleteIfExists(generatedSourceFile(sourcePath, entry.getValue().canonicalClassName()));
                }
            }
        }

        for (FxmlProcessor processor : processors) {
            processor.writeTo(sourcePath);
        }

        if (compiled.isEmpty()) {
            deleteContents(sourcePath);
            deleteContents(resourceDirectory);
        } else {
            List<FxmlBuilderInfo> builderInfos = compiled.entrySet()
                                                         .stream()
                                                         .map(entry -> new FxmlBuilderInfo(
                                                                 Path.of(entry.getKey()),
                                                                 entry.getValue().canonicalClassName(),
                                                                 entry.getValue().requiredModules()))
                                                         .toList();
            Files.deleteIfExists(sourcePath.resolve("module-info.java"));
            new Fx2jProcessor(rootPackage, builderInfos, modular).writeSourceFiles(sourcePath, resourceDirectory);
        }

        new IncrementalState(fxmlRoot.toString(), modular, classpathRootPaths, compiled, failed).write(stateFile);
    }

    @Input
    public abstract SetProperty<String> getIncludes();

    /**
     * Identifies an fxml file by its path relative to the fxml resource root. Real paths are used so a file is
     * identified the same way whether Gradle reports it or an fx:include in another file refers to it.
     */
    private static String toKey(Path fxmlRoot, Path file) {
        return fxmlRoot.relativize(toRealPath(file)).toString().replace(File.separatorChar, '/');
    }

    @OutputDirectory
    public abstract DirectoryProperty getGeneratedResourceDirectory();

    /**
     * Determines the classes in classpath directories whose API changed. Gradle only reports the class files whose ABI
     * changed, since the classpath is a {@link CompileClasspath}.
     *
     * @return the binary names of the changed classes, or null if every fxml file has to be recompiled
     */
    private Set<String> findChangedClasses(InputChanges inputChanges, List<File> classpathRoots) {
        Set<String> changedClasses = new HashSet<>();
        for (FileChange change : inputChanges.getFileChanges(getClassPathFiles())) {
            if (change.getFileType() == FileType.DIRECTORY) {
                continue;
            }

            if (classpathRoots.contains(change.getFile())) {
                LOGGER.info("Classpath entry {} changed, compiling all fxml files", change.getFile());
                return null;
            }

            String normalizedPath = change.getNormalizedPath().replace('\\', '/');
            if (!normalizedPath.endsWith(".class")) {
                continue;
            }

            String className = normalizedPath.substring(0, normalizedPath.length() - ".class".length())
                                             .replace('/', '.');
            if (className.equals("module-info") || className.endsWith(".module-info")) {
                LOGGER.info("Module descriptor {} changed, compiling all fxml files", change.getFile());
                return null;
            }

            changedClasses.add(className);
        }

        if (!changedClasses.isEmpty()) {
            LOGGER.info("{} classes changed on the classpath", changedClasses.size());
            LOGGER.debug("Changed classes: {}", changedClasses);
        }
        return changedClasses;
    }

    private Set<String> findKeysToProcess(InputChanges inputChanges, IncrementalState previousState, Path fxmlRoot,
                                          Set<String> fxmlKeys, Set<String> changedClasses) {
        Set<String> changedKeys = new HashSet<>();
        Stream.concat(fileChanges(inputChanges, getFxmlFiles()), fileChanges(inputChanges, getIncludableFxmlFiles()))
              .filter(change -> change.getFileType() == FileType.FILE ||
                                change.getChangeType() == ChangeType.REMOVED)
              .map(change -> toKey(fxmlRoot, change.getFile().toPath()))
              .forEach(changedKeys::add);

        Set<String> keysToProcess = new LinkedHashSet<>();
        for (String key : fxmlKeys) {
            CompiledFxml previouslyCompiled = previousState.compiled().get(key);
            // Files without a previous result are new, or failed and have no recorded includes, so they are retried
            if (previouslyCompiled == null || changedKeys.contains(key) ||
                previouslyCompiled.includes().stream().anyMatch(changedKeys::contains) ||
                dependsOnChangedClass(previouslyCompiled, changedClasses)) {
                keysToProcess.add(key);
            }
        }
        return keysToProcess;
    }

    private static boolean dependsOnChangedClass(CompiledFxml compiledFxml, Set<String> changedClasses) {
        if (changedClasses.isEmpty()) {
            return false;
        }

        Set<String> classDependencies = compiledFxml.classDependencies();
        return classDependencies.contains(ClassDependencyCollector.ANY_CLASS) ||
               changedClasses.stream().anyMatch(classDependencies::contains);
    }

    private static void deleteContents(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder())
                 .filter(file -> !file.equals(directory))
                 .map(Path::toFile)
                 .forEach(File::delete);
        }
    }

    private static Path generatedSourceFile(Path sourcePath, String canonicalClassName) {
        return sourcePath.resolve(canonicalClassName.replace('.', File.separatorChar) + ".java");
    }

    private static void checkClassNameCollisions(Map<String, CompiledFxml> compiled) {
        List<String> classNameCollisions = compiled.entrySet()
                                                   .stream()
                                                   .collect(Collectors.groupingBy(
                                                           entry -> entry.getValue().canonicalClassName(),
                                                           LinkedHashMap::new, Collectors.toList()))
                                                   .values()
                                                   .stream()
                                                   .filter(groupedResults -> groupedResults.size() > 1)
                                                   .flatMap(Collection::stream)
                                                   .map(entry -> "File: %s ClassName: %s".formatted(
                                                           entry.getKey(), entry.getValue().canonicalClassName()))
                                                   .toList();

        if (!classNameCollisions.isEmpty()) {
            throw new ClassNameCollisionException(
                    "Following files resolve to the same class: %s".formatted(classNameCollisions));
        }
    }

    private static Stream<FileChange> fileChanges(InputChanges inputChanges, ConfigurableFileCollection files) {
        List<FileChange> changes = new ArrayList<>();
        inputChanges.getFileChanges(files).forEach(changes::add);
        return changes.stream();
    }

    private record FxmlFileFilter(Set<PathMatcher> includes, Set<PathMatcher> excludes) {

        static FxmlFileFilter of(Set<String> includes, Set<String> excludes) {
            return new FxmlFileFilter(convertToGlobPathMatchers(includes), convertToGlobPathMatchers(excludes));
        }

        private static Set<PathMatcher> convertToGlobPathMatchers(Set<String> patterns) {
            FileSystem fileSystem = FileSystems.getDefault();
            return patterns.stream()
                           .map(pattern -> "glob:" + pattern)
                           .map(fileSystem::getPathMatcher)
                           .collect(Collectors.toSet());
        }

        /**
         * @param compiled whether to match the fxml files builders are generated for, or the other fxml files
         */
        boolean matches(FileTreeElement element, boolean compiled) {
            return element.getName().endsWith(".fxml") && isCompiled(element) == compiled;
        }

        private boolean isCompiled(FileTreeElement element) {
            return (includes.isEmpty() || matchesAny(element, includes)) && !matchesAny(element, excludes);
        }

        private static boolean matchesAny(FileTreeElement element, Set<PathMatcher> matchers) {
            Path relativePath = Path.of(element.getRelativePath().getPathString());
            return matchers.stream().anyMatch(matcher -> matcher.matches(relativePath));
        }
    }

    private record CompilationClassLoader(URLClassLoader urlClassLoader, ClassLoader loader, boolean modular)
            implements AutoCloseable {

        static CompilationClassLoader create(Set<File> classpathFiles, boolean modularizeIfPossible, boolean strict) {
            URL[] classpath = classpathFiles.stream().map(File::toURI).map(uri -> {
                try {
                    return uri.toURL();
                } catch (MalformedURLException e) {
                    throw new RuntimeException(e);
                }
            }).toArray(URL[]::new);

            URLClassLoader urlClassLoader = new URLClassLoader(classpath, CompileFx2jTask.class.getClassLoader());
            if (!modularizeIfPossible) {
                return new CompilationClassLoader(urlClassLoader, urlClassLoader, false);
            }

            try {
                ModuleLayer boot = ModuleLayer.boot();
                Configuration parent = boot.configuration();
                ModuleFinder finder = ModuleFinder.of(classpathFiles.stream().map(File::toPath).toArray(Path[]::new));
                Set<String> modules = finder.findAll()
                                            .stream()
                                            .map(ModuleReference::descriptor)
                                            .map(ModuleDescriptor::name)
                                            .collect(Collectors.toSet());
                Configuration cf = parent.resolveAndBind(finder, ModuleFinder.of(), modules);
                ClassLoader loader = boot.defineModulesWithOneLoader(cf, urlClassLoader)
                                         .findLoader(modules.stream().findFirst().orElseThrow());
                return new CompilationClassLoader(urlClassLoader, loader, true);
            } catch (Exception exception) {
                if (strict) {
                    closeQuietly(urlClassLoader);
                    throw new CompilationException("Unable to create modular class loader", exception);
                }

                LOGGER.warn("Unable to create modular class loader");
                LOGGER.info("", exception);
                return new CompilationClassLoader(urlClassLoader, urlClassLoader, false);
            }
        }

        private static void closeQuietly(URLClassLoader urlClassLoader) {
            try {
                urlClassLoader.close();
            } catch (IOException exception) {
                LOGGER.debug("Unable to close class loader", exception);
            }
        }

        @Override
        public void close() throws IOException {
            urlClassLoader.close();
        }
    }
}
