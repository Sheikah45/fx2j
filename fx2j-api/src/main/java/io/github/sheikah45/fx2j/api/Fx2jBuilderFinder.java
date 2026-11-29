package io.github.sheikah45.fx2j.api;

import org.jspecify.annotations.Nullable;

import java.net.URL;

/**
 * Service that finds the builder generated for an fxml file. One implementation is generated for every set of
 * compiled fxml files and registered as a provider of this service, so {@link Fx2jLoader} can discover it through
 * {@link java.util.ServiceLoader}.
 */
public interface Fx2jBuilderFinder {

    /**
     * The generated implementation matches the path of the location against the paths of the compiled fxml files
     * relative to the fxml resource directory.
     *
     * @param location the location of an fxml file
     * @return a new builder for the fxml file. Null when the location is null or no builder was generated for it
     */
    @Nullable Fx2jBuilder<?, ?> findBuilder(@Nullable URL location);

}
