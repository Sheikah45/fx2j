package io.github.sheikah45.fx2j.api;

import javafx.fxml.FXMLLoader;
import javafx.fxml.LoadListener;
import javafx.util.Builder;
import javafx.util.BuilderFactory;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.ServiceLoader;
import java.util.function.Function;

/**
 * Loads fxml files through the builders fx2j generated for them, with an API that mirrors
 * {@link FXMLLoader}. Use it in place of {@link FXMLLoader} by setting the same properties and calling
 * {@link #load()}.
 * <p>The builders are found through the {@link Fx2jBuilderFinder} services available to {@link ServiceLoader}. When
 * none of them has a builder for the location, or every builder found fails, the file is loaded with
 * {@link FXMLLoader} instead if javafx.fxml is available. The builder factory, charset, class loader and load
 * listener are only used by this fallback.
 */
@SuppressWarnings({"unchecked", "unused"})
public class Fx2jLoader {

    private static final System.Logger LOGGER = System.getLogger(Fx2jLoader.class.getCanonicalName());

    private static final List<Fx2jBuilderFinder> BUILDER_FINDERS = ServiceLoader.load(Fx2jBuilderFinder.class)
                                                                                .stream()
                                                                                .map(ServiceLoader.Provider::get)
                                                                                .toList();
    private static final boolean FALL_BACK_TO_FXML;

    static {
        boolean fxmlLoaderExists;
        try {
            Class.forName("javafx.fxml.FXMLLoader", false, Fx2jLoader.class.getClassLoader());
            fxmlLoaderExists = true;
        } catch (ClassNotFoundException e) {
            fxmlLoaderExists = false;
        }
        FALL_BACK_TO_FXML = fxmlLoaderExists;
    }


    private @Nullable URL location;
    private @Nullable ResourceBundle resources;
    private @Nullable Object root;
    private @Nullable Object controller;
    private @Nullable Function<Class<?>, Builder<?>> builderFactory;
    private @Nullable Function<Class<?>, @Nullable Object> controllerFactory;
    private @Nullable Charset charset;
    private @Nullable ClassLoader classLoader;
    private @Nullable LoadListener loadListener;

    /**
     * Creates a loader with nothing set. Set the location before calling {@link #load()}.
     */
    public Fx2jLoader() {}

    /**
     * Returns the controller factory.
     *
     * @return the factory that creates the controller from its type when no controller is set
     */
    public @Nullable Function<Class<?>, @Nullable Object> getControllerFactory() {
        return controllerFactory;
    }

    /**
     * Sets the controller factory.
     *
     * @param controllerFactory the factory that creates the controller from its type when no controller is set
     * @see FXMLLoader#setControllerFactory(javafx.util.Callback)
     */
    public void setControllerFactory(@Nullable Function<Class<?>, @Nullable Object> controllerFactory) {
        this.controllerFactory = controllerFactory;
    }

    /**
     * Returns the resource bundle.
     *
     * @return the resource bundle that resource references are resolved with
     */
    public @Nullable ResourceBundle getResources() {
        return resources;
    }

    /**
     * Sets the resource bundle.
     *
     * @param resources the resource bundle that resource references are resolved with
     * @see FXMLLoader#setResources(ResourceBundle)
     */
    public void setResources(@Nullable ResourceBundle resources) {
        this.resources = resources;
    }

    /**
     * Returns the root object.
     *
     * @param <T> the type of the root object, cast to without checking
     * @return the root to use for an fx:root element, or after a load the loaded root object
     */
    public <T> @Nullable T getRoot() {
        return (T) root;
    }

    /**
     * Sets the root object.
     *
     * @param root the root to use for an fx:root element
     * @see FXMLLoader#setRoot(Object)
     */
    public void setRoot(@Nullable Object root) {
        this.root = root;
    }

    /**
     * Returns the controller.
     *
     * @param <T> the type of the controller, cast to without checking
     * @return the controller to use, or after a load the controller of the loaded file
     */
    public <T> @Nullable T getController() {
        return (T) controller;
    }

    /**
     * Sets the controller.
     *
     * @param controller the controller to use instead of creating one
     * @see FXMLLoader#setController(Object)
     */
    public void setController(@Nullable Object controller) {
        this.controller = controller;
    }

    /**
     * Returns the builder factory.
     *
     * @return the builder factory used by the {@link FXMLLoader} fallback
     */
    public @Nullable Function<Class<?>, Builder<?>> getBuilderFactory() {
        return builderFactory;
    }

    /**
     * Only used by the {@link FXMLLoader} fallback.
     *
     * @param builderFactory the builder factory
     * @see FXMLLoader#setBuilderFactory(BuilderFactory)
     */
    public void setBuilderFactory(@Nullable Function<Class<?>, Builder<?>> builderFactory) {
        this.builderFactory = builderFactory;
    }

    /**
     * Loads the fxml file at the location. Each {@link Fx2jBuilderFinder} is asked for a builder in turn, and the
     * first builder that builds a root object without throwing is used. A builder that throws is logged as a warning
     * and skipped. When no builder succeeds, the file is loaded with {@link FXMLLoader} if javafx.fxml is available.
     * Afterwards {@link #getController()} and {@link #getRoot()} return the loaded controller and root object.
     *
     * @param <T> the type of the root object, cast to without checking
     * @return the loaded root object
     * @throws IOException              if the {@link FXMLLoader} fallback fails to load the file
     * @throws IllegalArgumentException if no builder succeeds and javafx.fxml is not available
     */
    @SuppressWarnings("UnusedReturnValue")
    public <T> T load() throws IOException {
        for (Fx2jBuilderFinder finder : BUILDER_FINDERS) {
            Fx2jBuilder<? super Object, ? super Object> builder = (Fx2jBuilder<? super Object, ? super Object>) finder.findBuilder(
                    location);
            if (builder != null) {
                try {
                    builder.build(controller, root, resources, controllerFactory);
                    setController(builder.getController());
                    setRoot(builder.getRoot());
                    return (T) Objects.requireNonNull(builder.getRoot(), "builder did not produce a root");
                } catch (Exception exception) {
                    LOGGER.log(System.Logger.Level.WARNING,
                               () -> "%s failed during build falling back".formatted(builder.getClass()), exception);
                }
            }
        }

        if (FALL_BACK_TO_FXML) {
            return loadFromFxml();
        }

        throw new IllegalArgumentException("Cannot find builder for location %s".formatted(getLocation()));
    }

    /**
     * Returns the location of the fxml file.
     *
     * @return the location of the fxml file to load
     */
    public @Nullable URL getLocation() {
        return location;
    }

    /**
     * Sets the location of the fxml file.
     *
     * @param location the location of the fxml file to load. Builders are looked up by its path
     * @see FXMLLoader#setLocation(URL)
     */
    public void setLocation(@Nullable URL location) {
        this.location = location;
    }

    /**
     * Returns the charset.
     *
     * @return the charset used by the {@link FXMLLoader} fallback
     */
    public @Nullable Charset getCharset() {
        return charset;
    }

    /**
     * Only used by the {@link FXMLLoader} fallback.
     *
     * @param charset the charset of the fxml file
     * @see FXMLLoader#setCharset(Charset)
     */
    public void setCharset(@Nullable Charset charset) {
        this.charset = charset;
    }

    /**
     * Returns the class loader.
     *
     * @return the class loader used by the {@link FXMLLoader} fallback
     */
    public @Nullable ClassLoader getClassLoader() {
        return classLoader;
    }

    /**
     * Only used by the {@link FXMLLoader} fallback.
     *
     * @param classLoader the class loader
     * @see FXMLLoader#setClassLoader(ClassLoader)
     */
    public void setClassLoader(@Nullable ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    /**
     * Returns the load listener.
     *
     * @return the load listener used by the {@link FXMLLoader} fallback
     */
    public @Nullable LoadListener getLoadListener() {
        return loadListener;
    }

    /**
     * Only used by the {@link FXMLLoader} fallback.
     *
     * @param loadListener the load listener
     * @see FXMLLoader#setLoadListener(LoadListener)
     */
    public void setLoadListener(@Nullable LoadListener loadListener) {
        this.loadListener = loadListener;
    }

    private <T> T loadFromFxml() throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader();
        if (resources != null) {
            fxmlLoader.setResources(resources);
        }
        if (location != null) {
            fxmlLoader.setLocation(location);
        }
        if (controller != null) {
            fxmlLoader.setController(controller);
        }
        if (classLoader != null) {
            fxmlLoader.setClassLoader(classLoader);
        }
        if (charset != null) {
            fxmlLoader.setCharset(charset);
        }
        if (loadListener != null) {
            fxmlLoader.setLoadListener(loadListener);
        }
        if (root != null) {
            fxmlLoader.setRoot(root);
        }
        if (controllerFactory != null) {
            fxmlLoader.setControllerFactory(controllerFactory::apply);
        }
        if (builderFactory != null) {
            fxmlLoader.setBuilderFactory(builderFactory::apply);
        }

        fxmlLoader.load();
        setController(fxmlLoader.getController());
        setRoot(fxmlLoader.getRoot());

        return fxmlLoader.getRoot();
    }
}
