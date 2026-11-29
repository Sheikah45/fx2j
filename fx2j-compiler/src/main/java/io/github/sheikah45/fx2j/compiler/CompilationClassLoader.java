package io.github.sheikah45.fx2j.compiler;

import java.io.IOException;
import java.lang.module.Configuration;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The class loader the fxml files are processed with. It loads the classpath as modules when possible, which decides
 * whether a module-info is generated.
 */
record CompilationClassLoader(URLClassLoader urlClassLoader, ClassLoader loader, boolean modular)
        implements AutoCloseable {

    static CompilationClassLoader create(List<Path> classpath, boolean modularizeIfPossible, boolean strict,
                                         Fx2jLogger logger) {
        URL[] urls = classpath.stream().map(Path::toUri).map(uri -> {
            try {
                return uri.toURL();
            } catch (MalformedURLException e) {
                throw new IllegalArgumentException(e);
            }
        }).toArray(URL[]::new);

        URLClassLoader urlClassLoader = new URLClassLoader(urls, CompilationClassLoader.class.getClassLoader());
        if (!modularizeIfPossible) {
            return new CompilationClassLoader(urlClassLoader, urlClassLoader, false);
        }

        try {
            ModuleLayer boot = ModuleLayer.boot();
            Configuration parent = boot.configuration();
            ModuleFinder finder = ModuleFinder.of(classpath.toArray(Path[]::new));
            Set<String> modules = finder.findAll()
                                        .stream()
                                        .map(ModuleReference::descriptor)
                                        .map(ModuleDescriptor::name)
                                        .collect(Collectors.toSet());
            if (modules.isEmpty()) {
                return new CompilationClassLoader(urlClassLoader, urlClassLoader, false);
            }

            Configuration cf = parent.resolveAndBind(finder, ModuleFinder.of(), modules);
            ClassLoader loader = boot.defineModulesWithOneLoader(cf, urlClassLoader)
                                     .findLoader(modules.stream().findFirst().orElseThrow());
            return new CompilationClassLoader(urlClassLoader, loader, true);
        } catch (Exception exception) {
            if (strict) {
                closeQuietly(urlClassLoader, logger);
                throw new Fx2jCompilationException("Unable to create modular class loader", exception);
            }

            logger.warn("Unable to create modular class loader");
            logger.info("", exception);
            return new CompilationClassLoader(urlClassLoader, urlClassLoader, false);
        }
    }

    private static void closeQuietly(URLClassLoader urlClassLoader, Fx2jLogger logger) {
        try {
            urlClassLoader.close();
        } catch (IOException exception) {
            logger.debug("Unable to close class loader", exception);
        }
    }

    @Override
    public void close() throws IOException {
        urlClassLoader.close();
    }
}
