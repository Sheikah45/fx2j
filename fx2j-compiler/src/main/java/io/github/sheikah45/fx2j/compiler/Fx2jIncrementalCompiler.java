package io.github.sheikah45.fx2j.compiler;

import io.github.sheikah45.fx2j.compiler.IncrementalState.CompiledFxml;
import io.github.sheikah45.fx2j.processor.Fx2jProcessor;
import io.github.sheikah45.fx2j.processor.FxmlBuilderInfo;
import io.github.sheikah45.fx2j.processor.FxmlProcessor;
import io.github.sheikah45.fx2j.processor.ProcessorException;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Generates a builder class for every fxml file, plus the Fx2jBuilderFinder, ServiceProvider file and module-info that
 * tie them together, independently of the build tool.
 * <p>
 * The compilation is incremental. It reprocesses the changed fxml files, the files that include them through
 * fx:include, and the files that depend on changed classes in classpath directories, then regenerates the shared files
 * from what it recorded about the unchanged builders. Everything that can fail happens before the outputs are touched,
 * so a failed compilation leaves the outputs and the recorded state as they were.
 */
public final class Fx2jIncrementalCompiler {

    private final Path sourceOutputDirectory;
    private final Path resourceOutputDirectory;
    private final Path stateFile;
    private final String basePackage;
    private final boolean strict;
    private final boolean modularizeIfPossible;
    private final Fx2jLogger logger;

    /**
     * Creates a compiler that writes to the given outputs. Compilations of the same fxml files have to use the same
     * outputs and state file to be incremental.
     *
     * @param sourceOutputDirectory   the directory the builder sources, the Fx2jBuilderFinder and the module-info are
     *                                written to. It is owned by the compiler, which deletes anything else in it
     * @param resourceOutputDirectory the directory the ServiceProvider file is written to. It is owned by the
     *                                compiler, which deletes anything else in it
     * @param stateFile               the file the compiler records its incremental state in, so the next
     *                                compilation only has to process what changed
     * @param basePackage             the root package of the builders
     * @param strict                  whether fxml files that fail to compile fail the compilation
     * @param modularizeIfPossible    whether to generate a module-info when the classpath allows it
     * @param logger                  receives the log output of the compiler
     */
    public Fx2jIncrementalCompiler(Path sourceOutputDirectory, Path resourceOutputDirectory, Path stateFile,
                                   String basePackage, boolean strict, boolean modularizeIfPossible,
                                   Fx2jLogger logger) {
        this.sourceOutputDirectory = Objects.requireNonNull(sourceOutputDirectory,
                                                            "sourceOutputDirectory must not be null");
        this.resourceOutputDirectory = Objects.requireNonNull(resourceOutputDirectory,
                                                              "resourceOutputDirectory must not be null");
        this.stateFile = Objects.requireNonNull(stateFile, "stateFile must not be null");
        this.basePackage = Objects.requireNonNull(basePackage, "basePackage must not be null");
        this.strict = strict;
        this.modularizeIfPossible = modularizeIfPossible;
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    /**
     * Generates the builders for the fxml files of the request. Only the fxml files affected by the changes are
     * processed, unless the changes are {@link Fx2jChanges.Full full} or the state recorded by the previous
     * compilation cannot be used, in which case every fxml file is processed.
     *
     * @param request what to compile
     * @param changes what changed since the previous compilation
     * @return what the compilation changed in the source output directory
     * @throws Fx2jCompilationException if the compilation fails, in which case the outputs are left as they were
     * @throws IOException              if the outputs cannot be written
     */
    public Fx2jCompileResult compile(Fx2jCompileRequest request, Fx2jChanges changes) throws IOException {
        Files.createDirectories(sourceOutputDirectory);
        Files.createDirectories(resourceOutputDirectory);
        Path fxmlResourceDirectory = request.fxmlResourceDirectory();
        Path fxmlRoot = toRealPath(fxmlResourceDirectory);
        List<Path> classpath = request.classpath();
        List<String> classpathRootPaths = classpath.stream().map(path -> path.toAbsolutePath().toString()).toList();

        Map<String, Path> fxmlFiles = new LinkedHashMap<>();
        for (Path file : request.fxmlFiles()) {
            fxmlFiles.put(toKey(fxmlRoot, file), file);
        }
        Set<String> keysToProcess;
        IncrementalState previousState;

        switch (changes) {
            case Fx2jChanges.Full(String reason) -> {
                logger.info("%s, compiling all fxml files".formatted(reason));
                previousState = null;
                keysToProcess = fxmlFiles.keySet();
            }
            case Fx2jChanges.Incremental incremental -> {
                previousState = readPreviousState(fxmlRoot, classpathRootPaths, sourceOutputDirectory);
                keysToProcess = previousState == null ?
                                fxmlFiles.keySet() :
                                findKeysToProcess(incremental, previousState, fxmlRoot, fxmlFiles.keySet());
            }
        }

        String rootPackage = basePackage;
        boolean modular = previousState == null ? modularizeIfPossible : previousState.modular();
        Map<String, CompiledFxml> newlyCompiled = new LinkedHashMap<>();
        Set<String> failed = new LinkedHashSet<>();
        List<FxmlProcessor> processors = new ArrayList<>();

        // Everything that can fail happens before the outputs are touched, so a failed compilation leaves the outputs
        // and the state file as they were and the next compilation can still be incremental
        CompilationClassLoader classLoader = null;
        try {
            if (!keysToProcess.isEmpty()) {
                classLoader = CompilationClassLoader.create(classpath, modularizeIfPossible, strict, logger);
                modular = classLoader.modular();
                if (previousState != null && previousState.modular() != modular) {
                    // The required modules recorded for the unchanged builders depend on the class loader
                    logger.info("Modularization changed since the previous execution, compiling all fxml files");
                    previousState = null;
                    keysToProcess = fxmlFiles.keySet();
                }
            }

            if (previousState == null) {
                logger.info("Compiling all %d fxml files".formatted(fxmlFiles.size()));
            } else {
                logger.info("Compiling %d out of %d fxml files incrementally".formatted(keysToProcess.size(),
                                                                                        fxmlFiles.size()));
            }

            ClassDependencyCollector dependencyCollector = new ClassDependencyCollector(
                    classpath.stream().filter(Files::isDirectory).toList(), logger);
            for (String key : keysToProcess) {
                Path file = Objects.requireNonNull(fxmlFiles.get(key));
                try {
                    FxmlProcessor processor = new FxmlProcessor(file, fxmlResourceDirectory, rootPackage,
                                                                // Created above whenever there are keys to process
                                                                Objects.requireNonNull(classLoader).loader());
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

                    logger.debug("Compiled %s".formatted(file));
                } catch (Exception exception) {
                    failed.add(key);
                    logger.warn("Failed to compile `%s` due to %s".formatted(file, exception.getMessage()));
                    if (exception instanceof ProcessorException processorException) {
                        logger.info("Failed node: \n %s".formatted(processorException.getNode()));
                        Throwable cause = processorException.getCause();
                        if (cause != null) {
                            logger.debug("Caused by:", cause);
                        }
                    } else {
                        logger.debug("Caused by:", exception);
                    }
                }
            }
        } finally {
            if (classLoader != null) {
                classLoader.close();
            }
        }

        logger.info("%d out of %d files compiled".formatted(keysToProcess.size() - failed.size(),
                                                            keysToProcess.size()));

        if (strict && !failed.isEmpty()) {
            throw new Fx2jCompilationException(
                    "Some files failed to be compiled and the strict option is selected. See the log output for more details");
        }

        // The builders from earlier compilations that are still valid, followed by the ones compiled now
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

        Set<String> generatedClassesBefore = listGeneratedClasses(sourceOutputDirectory);

        // From here on the outputs change. Without a state file a failure from now on leads to a full compilation.
        Files.deleteIfExists(stateFile);

        if (previousState == null) {
            deleteContents(sourceOutputDirectory);
            deleteContents(resourceOutputDirectory);
        } else {
            for (Map.Entry<String, CompiledFxml> entry : previousState.compiled().entrySet()) {
                if (!compiled.containsKey(entry.getKey()) || newlyCompiled.containsKey(entry.getKey())) {
                    Files.deleteIfExists(
                            generatedSourceFile(sourceOutputDirectory, entry.getValue().canonicalClassName()));
                }
            }
        }

        List<Path> writtenSourceFiles = new ArrayList<>();
        for (FxmlProcessor processor : processors) {
            processor.writeTo(sourceOutputDirectory);
            writtenSourceFiles.add(generatedSourceFile(sourceOutputDirectory, processor.getCanonicalClassName()));
        }

        Path moduleInfoFile = sourceOutputDirectory.resolve("module-info.java");
        if (compiled.isEmpty()) {
            deleteContents(sourceOutputDirectory);
            deleteContents(resourceOutputDirectory);
        } else {
            List<FxmlBuilderInfo> builderInfos = compiled.entrySet()
                                                         .stream()
                                                         .map(entry -> new FxmlBuilderInfo(
                                                                 Path.of(entry.getKey()),
                                                                 entry.getValue().canonicalClassName(),
                                                                 entry.getValue().requiredModules()))
                                                         .toList();
            Files.deleteIfExists(moduleInfoFile);
            Fx2jProcessor fx2jProcessor = new Fx2jProcessor(rootPackage, builderInfos, modular);
            fx2jProcessor.writeSourceFiles(sourceOutputDirectory, resourceOutputDirectory);
            writtenSourceFiles.add(
                    generatedSourceFile(sourceOutputDirectory, fx2jProcessor.getBuilderFinderCanonicalClassName()));
            if (modular) {
                writtenSourceFiles.add(moduleInfoFile);
            }
        }

        new IncrementalState(fxmlRoot.toString(), modular, classpathRootPaths, compiled, failed).write(stateFile);

        Set<String> removedClassNames = new HashSet<>(generatedClassesBefore);
        removedClassNames.removeAll(listGeneratedClasses(sourceOutputDirectory));
        return new Fx2jCompileResult(previousState == null, writtenSourceFiles, removedClassNames,
                                     modular && !compiled.isEmpty());
    }

    private static Path toRealPath(Path path) {
        Path absolutePath = path.toAbsolutePath().normalize();
        try {
            return Files.exists(absolutePath) ? absolutePath.toRealPath() : absolutePath;
        } catch (IOException exception) {
            return absolutePath;
        }
    }

    /**
     * Identifies an fxml file by its path relative to the fxml resource root. Real paths are used so a file is
     * identified the same way whether the build tool reports it or an fx:include in another file refers to it.
     */
    private static String toKey(Path fxmlRoot, Path file) {
        return fxmlRoot.relativize(toRealPath(file)).toString().replace(File.separatorChar, '/');
    }

    private @Nullable IncrementalState readPreviousState(Path fxmlRoot, List<String> classpathRootPaths,
                                                         Path sourcePath) {
        IncrementalState previousState = IncrementalState.read(stateFile, logger);
        if (previousState == null) {
            logger.info("No usable incremental state found, compiling all fxml files");
            return null;
        }

        if (!previousState.fxmlRoot().equals(fxmlRoot.toString())) {
            logger.info("The fxml resource directory changed, compiling all fxml files");
            return null;
        }

        if (!previousState.classpathRoots().equals(classpathRootPaths)) {
            logger.info("The classpath entries changed, compiling all fxml files");
            return null;
        }

        boolean sourcesMissing = previousState.compiled()
                                              .values()
                                              .stream()
                                              .map(CompiledFxml::canonicalClassName)
                                              .anyMatch(className -> !Files.isRegularFile(
                                                      generatedSourceFile(sourcePath, className)));
        if (sourcesMissing) {
            logger.info("Generated sources are missing, compiling all fxml files");
            return null;
        }

        return previousState;
    }

    private Set<String> findKeysToProcess(Fx2jChanges.Incremental changes, IncrementalState previousState,
                                          Path fxmlRoot, Set<String> fxmlKeys) {
        Set<String> changedKeys = changes.changedFxmlFiles()
                                         .stream()
                                         .map(file -> toKey(fxmlRoot, file))
                                         .collect(Collectors.toSet());
        Set<String> changedClasses = changes.changedClasses();
        if (!changedClasses.isEmpty()) {
            logger.info("%d classes changed on the classpath".formatted(changedClasses.size()));
            logger.debug("Changed classes: %s".formatted(changedClasses));
        }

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
            throw new Fx2jClassNameCollisionException(
                    "Following files resolve to the same class: %s".formatted(classNameCollisions));
        }
    }

    /**
     * @return the binary names of the classes generated into the source directory, excluding the module-info
     */
    private static Set<String> listGeneratedClasses(Path sourcePath) throws IOException {
        if (!Files.isDirectory(sourcePath)) {
            return Set.of();
        }

        try (Stream<Path> files = Files.walk(sourcePath)) {
            return files.filter(Files::isRegularFile)
                        .map(file -> sourcePath.relativize(file).toString().replace(File.separatorChar, '/'))
                        .filter(path -> path.endsWith(".java") && !path.equals("module-info.java"))
                        .map(path -> path.substring(0, path.length() - ".java".length()).replace('/', '.'))
                        .collect(Collectors.toSet());
        }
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

    private static boolean dependsOnChangedClass(CompiledFxml compiledFxml, Set<String> changedClasses) {
        if (changedClasses.isEmpty()) {
            return false;
        }

        Set<String> classDependencies = compiledFxml.classDependencies();
        return classDependencies.contains(ClassDependencyCollector.ANY_CLASS) ||
               changedClasses.stream().anyMatch(classDependencies::contains);
    }
}
