package io.github.sheikah45.fx2j.gradle.plugin;

import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;

public interface Fx2jPluginExtension {
    Property<String> getBaseSourceSetName();
    Property<String> getBasePackage();
    Property<Boolean> getStrict();

    Property<Boolean> getModularizeIfPossible();

    /**
     * Whether compileFx2j recompiles every fxml file whenever it runs, instead of only the fxml files affected by a
     * change. Defaults to false.
     */
    Property<Boolean> getForceFullCompile();
    SetProperty<String> getExcludes();
    SetProperty<String> getIncludes();
}
