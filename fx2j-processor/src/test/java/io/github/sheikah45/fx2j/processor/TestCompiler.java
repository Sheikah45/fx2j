package io.github.sheikah45.fx2j.processor;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.lang.module.Configuration;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class TestCompiler {

    @SuppressWarnings("unchecked")
    public static <T> Class<T> compileAndLoadClass(Path compiledClassOutputPath,
                                                   Collection<FxmlProcessor> fxmlProcessors,
                                                   String className, boolean modular) {
        List<Path> filteredClasspath = getFilteredClasspath();
        Fx2jProcessor fx2jProcessor = new Fx2jProcessor(determineRootPackage(fxmlProcessors), fxmlProcessors.stream()
                                                                                                            .map(FxmlProcessor::getBuilderInfo)
                                                                                                            .toList(),
                                                        modular);
        Collection<JavaFileObject> compilationUnits = new HashSet<>(fx2jProcessor.createJavaFileObjects());
        fxmlProcessors.stream().map(FxmlProcessor::toJavaFileObject).forEach(compilationUnits::add);

        try {
            Files.createDirectories(compiledClassOutputPath);
            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            StandardJavaFileManager standardJavaFileManager = compiler.getStandardFileManager(null, null, null);
            standardJavaFileManager.setLocation(StandardLocation.CLASS_OUTPUT, List.of(
                    compiledClassOutputPath.toFile()));
            StandardLocation location = fx2jProcessor.isModular() ?
                                        StandardLocation.MODULE_PATH :
                                        StandardLocation.CLASS_PATH;
            standardJavaFileManager.setLocationFromPaths(location, (Collection<Path>) filteredClasspath);

            JavaCompiler.CompilationTask compilationTask = compiler.getTask(null, standardJavaFileManager, null, null,
                                                                            null, compilationUnits);
            Boolean success = compilationTask.call();
            if (!Boolean.TRUE.equals(success)) {
                throw new RuntimeException("Unable to compile files");
            }

        } catch (IOException e1) {
            throw new RuntimeException(e1);
        }

        try {
            ClassLoader classLoader = URLClassLoader.newInstance(new URL[]{compiledClassOutputPath.toUri().toURL()});
            if (fx2jProcessor.isModular()) {
                List<Path> classpath = Stream.concat(filteredClasspath.stream(), Stream.of(compiledClassOutputPath))
                                             .toList();

                classLoader = getModuleClassPathLoader(fx2jProcessor.getRootPackage(), classpath, classLoader);
            }

            return (Class<T>) classLoader.loadClass(className);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static List<Path> getFilteredClasspath() {
        String classpathString = System.getProperty("java.class.path");
        return Arrays.stream(classpathString.split(File.pathSeparator))
                     .filter(path -> (path.contains("fx2j-processor") && path.contains("test")) ||
                                     path.contains("fx2j-api") ||
                                     path.contains("javafx") ||
                                     path.contains("javapoet"))
                     .map(Path::of)
                     .toList();
    }

    public static ClassLoader getModuleClassPathLoader(String moduleName, Collection<Path> classpath,
                                                       ClassLoader classLoader) {
        ModuleLayer boot = ModuleLayer.boot();
        Configuration parent = boot.configuration();
        ModuleFinder moduleFinder = ModuleFinder.of(classpath.toArray(Path[]::new));

        Set<String> modules = moduleFinder.findAll()
                                          .stream()
                                          .map(ModuleReference::descriptor)
                                          .map(ModuleDescriptor::name)
                                          .collect(Collectors.toSet());

        Configuration configuration = parent.resolveAndBind(moduleFinder, ModuleFinder.of(), modules);
        return boot.defineModulesWithOneLoader(configuration, classLoader).findLoader(moduleName);
    }

    private static String determineRootPackage(Collection<FxmlProcessor> fxmlProcessors) {
        List<String> rootPackages = fxmlProcessors.stream().map(FxmlProcessor::getRootPackage).distinct().toList();

        if (rootPackages.isEmpty()) {
            throw new IllegalArgumentException("No root package detected");
        }

        if (rootPackages.size() != 1) {
            throw new IllegalArgumentException("Multiple processor root packages detected: %s".formatted(rootPackages));
        }

        return rootPackages.getFirst();
    }
}
