package io.github.sheikah45.fx2j.gradle.plugin;

import io.github.sheikah45.fx2j.gradle.plugin.exception.ClassNameCollisionException;
import io.github.sheikah45.fx2j.gradle.plugin.exception.CompilationException;
import io.github.sheikah45.fx2j.processor.Fx2jProcessor;
import io.github.sheikah45.fx2j.processor.FxmlProcessor;
import io.github.sheikah45.fx2j.processor.ProcessorException;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.file.FileTreeElement;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.CompileClasspath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SkipWhenEmpty;
import org.gradle.api.tasks.TaskAction;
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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@CacheableTask
public abstract class CompileFx2jTask extends DefaultTask {

    private static final Logger LOGGER = LoggerFactory.getLogger(CompileFx2jTask.class);

    @TaskAction
    public void compileFxml() throws IOException {
        Set<File> classpathFiles = getClassPathFiles().getFiles();

        URL[] classpath = classpathFiles.stream().map(File::toURI).map(uri -> {
            try {
                return uri.toURL();
            } catch (MalformedURLException e) {
                throw new RuntimeException(e);
            }
        }).toArray(URL[]::new);

        Path sourcePath = getSourceOutputDirectory().get().getAsFile().toPath();
        Files.createDirectories(sourcePath);
        Path resourceDirectory = getGeneratedResourceDirectory().get().getAsFile().toPath();
        Files.createDirectories(resourceDirectory);

        try (Stream<Path> sourceFiles = Files.walk(sourcePath);
             Stream<Path> resourceFiles = Files.walk(resourceDirectory)) {
            sourceFiles.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);

            resourceFiles.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }

        List<FxmlProcessor> processors = new ArrayList<>();

        String rootPackage = getFxmlBuilderPackage().get();

        boolean modularizeIfPossible = getModularizeIfPossible().get();
        try (URLClassLoader urlClassLoader = new URLClassLoader(classpath, getClass().getClassLoader())) {

            ClassLoader loader = urlClassLoader;
            Boolean strict = getStrict().get();
            if (modularizeIfPossible) {
                try {
                    ModuleLayer boot = ModuleLayer.boot();
                    Configuration parent = boot.configuration();
                    ModuleFinder finder = ModuleFinder.of(
                            classpathFiles.stream().map(File::toPath).toArray(Path[]::new));
                    Set<String> modules = finder.findAll()
                                                .stream()
                                                .map(ModuleReference::descriptor)
                                                .map(ModuleDescriptor::name)
                                                .collect(Collectors.toSet());
                    Configuration cf = parent.resolveAndBind(finder, ModuleFinder.of(), modules);
                    loader = boot.defineModulesWithOneLoader(cf, urlClassLoader)
                                 .findLoader(modules.stream().findFirst().orElseThrow());
                } catch (Exception exception) {
                    if (strict) {
                        throw new CompilationException("Unable to create modular class loader", exception);
                    }

                    LOGGER.warn("Unable to create modular class loader");
                    LOGGER.info("", exception);
                    modularizeIfPossible = false;
                }
            }

            int failed = 0;
            int numFxmlFiles = 0;
            for (File file : getFxmlFiles().getFiles()) {
                try {
                    numFxmlFiles++;

                    processors.add(new FxmlProcessor(file.toPath(),
                                                     getFxmlResourceDirectory().get().getAsFile().toPath(), rootPackage,
                                                     loader
                    ));

                    LOGGER.debug("Compiled {}", file);
                } catch (Exception exception) {
                    failed++;
                    LOGGER.warn("Failed to compile `%s` due to %s".formatted(file, exception.getMessage()));
                    if (exception instanceof ProcessorException processorException) {
                        LOGGER.info("Failed node: \n {}", processorException.getNode());
                        LOGGER.debug("Caused by:", processorException.getCause());
                    } else {
                        LOGGER.debug("Caused by:", exception);
                    }
                }
            }
            LOGGER.info("{} out of {} files compiled", numFxmlFiles - failed, numFxmlFiles);

            if (Boolean.TRUE.equals(strict) && failed != 0) {
                throw new CompilationException(
                        "Some files failed to be compiled and the strict option is selected. See the log output for more details");
            }

            List<String> classNameCollisions = processors.stream()
                                                         .collect(Collectors.groupingBy(
                                                                 FxmlProcessor::getCanonicalClassName))
                                                         .values()
                                                         .stream()
                                                         .filter(groupedResults -> groupedResults.size() > 1)
                                                         .flatMap(Collection::stream)
                                                         .map(processor -> "File: %s ClassName: %s".formatted(
                                                                 processor.getRelativeFilePath(),
                                                                 processor.getCanonicalClassName()))
                                                         .toList();

            if (!classNameCollisions.isEmpty()) {
                throw new ClassNameCollisionException(
                        "Following files resolve to the same class: %s".formatted(classNameCollisions));
            }
        }

        if (processors.isEmpty()) {
            return;
        }

        Fx2jProcessor fx2jProcessor = new Fx2jProcessor(processors, modularizeIfPossible);
        fx2jProcessor.writeSourceFiles(sourcePath, resourceDirectory);
    }

    /**
     * Classpath used to resolve the types referenced from the fxml files.
     */
    @CompileClasspath
    public abstract ConfigurableFileCollection getClassPathFiles();

    @OutputDirectory
    public abstract DirectoryProperty getSourceOutputDirectory();

    @Input
    public abstract Property<String> getFxmlBuilderPackage();

    @Input
    public abstract Property<Boolean> getStrict();

    @Input
    public abstract Property<Boolean> getModularizeIfPossible();

    @Input
    public abstract SetProperty<String> getIncludes();

    @OutputDirectory
    public abstract DirectoryProperty getGeneratedResourceDirectory();

    @InputFiles
    @SkipWhenEmpty
    @PathSensitive(PathSensitivity.RELATIVE)
    public FileTree getFxmlFiles() {
        Set<PathMatcher> includes = convertToGlobPathMatchers(getIncludes().get());
        Set<PathMatcher> excludes = convertToGlobPathMatchers(getExcludes().get());
        return getFxmlResourceDirectory().getAsFileTree().matching(patterns -> {
            patterns.include(element -> element.isDirectory() || isIncludedFxmlFile(element, includes));
            patterns.exclude(element -> !element.isDirectory() && matchesAny(element, excludes));
        });
    }

    private static Set<PathMatcher> convertToGlobPathMatchers(Set<String> patterns) {
        FileSystem fileSystem = FileSystems.getDefault();
        return patterns.stream()
                       .map(pattern -> "glob:" + pattern)
                       .map(fileSystem::getPathMatcher)
                       .collect(Collectors.toSet());
    }

    @Input
    public abstract SetProperty<String> getExcludes();

    /**
     * Root directory the fxml files are located in. Paths relative to this directory determine the generated
     * builder class names.
     */
    @Internal
    public abstract DirectoryProperty getFxmlResourceDirectory();

    private static boolean isIncludedFxmlFile(FileTreeElement element, Set<PathMatcher> includes) {
        return element.getName().endsWith(".fxml") && (includes.isEmpty() || matchesAny(element, includes));
    }

    private static boolean matchesAny(FileTreeElement element, Set<PathMatcher> matchers) {
        Path relativePath = Path.of(element.getRelativePath().getPathString());
        return matchers.stream().anyMatch(matcher -> matcher.matches(relativePath));
    }
}
