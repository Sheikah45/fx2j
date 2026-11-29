package io.github.sheikah45.fx2j.gradle.plugin;

import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;

/**
 * Configures the fx2j plugin, registered as the {@code fx2j} extension.
 */
public interface Fx2jPluginExtension {
    /**
     * The name of the source set whose resource directory contains the fxml files and whose classes they reference.
     * The builders are added to its runtime classpath. Defaults to {@code main}.
     *
     * @return the name of the base source set
     */
    Property<String> getBaseSourceSetName();

    /**
     * The root package of the generated builders, which is also the name of the builder module. Defaults to
     * {@code fx2j.builder}.
     *
     * @return the root package of the builders
     */
    Property<String> getBasePackage();

    /**
     * Whether fxml files that fail to compile fail the build. Otherwise they are skipped with a warning. Defaults to
     * false.
     *
     * @return whether the compilation is strict
     */
    Property<Boolean> getStrict();

    /**
     * Whether to generate a module-info for the builders when the classpath contains modules. Defaults to true.
     *
     * @return whether the builders are modularized when possible
     */
    Property<Boolean> getModularizeIfPossible();

    /**
     * Whether {@code compileFx2j} recompiles every fxml file whenever it runs, instead of only the fxml files affected
     * by a change. Defaults to false.
     *
     * @return whether every fxml file is always recompiled
     */
    Property<Boolean> getForceFullCompile();

    /**
     * Glob patterns of the fxml files not to generate builders for, relative to the resource directory of the base
     * source set. Defaults to none.
     *
     * @return the patterns of the fxml files not to compile
     */
    SetProperty<String> getExcludes();

    /**
     * Glob patterns of the fxml files to generate builders for, relative to the resource directory of the base source
     * set. Builders are generated for all fxml files when it is empty, which is the default.
     *
     * @return the patterns of the fxml files to compile
     */
    SetProperty<String> getIncludes();
}
