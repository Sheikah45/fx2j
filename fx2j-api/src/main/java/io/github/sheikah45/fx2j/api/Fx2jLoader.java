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

    public @Nullable Function<Class<?>, @Nullable Object> getControllerFactory() {
        return controllerFactory;
    }

    public void setControllerFactory(@Nullable Function<Class<?>, @Nullable Object> controllerFactory) {
        this.controllerFactory = controllerFactory;
    }

    public @Nullable ResourceBundle getResources() {
        return resources;
    }

    public void setResources(@Nullable ResourceBundle resources) {
        this.resources = resources;
    }

    public <T> @Nullable T getRoot() {
        return (T) root;
    }

    public void setRoot(@Nullable Object root) {
        this.root = root;
    }

    public <T> @Nullable T getController() {
        return (T) controller;
    }

    public void setController(@Nullable Object controller) {
        this.controller = controller;
    }

    public @Nullable Function<Class<?>, Builder<?>> getBuilderFactory() {
        return builderFactory;
    }

    /**
     * Only used for FXML fallback loader
     *
     * @see FXMLLoader#setBuilderFactory(BuilderFactory)
     */
    public void setBuilderFactory(@Nullable Function<Class<?>, Builder<?>> builderFactory) {
        this.builderFactory = builderFactory;
    }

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

    public @Nullable URL getLocation() {
        return location;
    }

    public @Nullable Charset getCharset() {
        return charset;
    }

    /**
     * Only used for FXML fallback loader
     *
     * @see FXMLLoader#setCharset(Charset)
     */
    public void setCharset(@Nullable Charset charset) {
        this.charset = charset;
    }

    public @Nullable ClassLoader getClassLoader() {
        return classLoader;
    }

    /**
     * Only used for FXML fallback loader
     *
     * @see FXMLLoader#setClassLoader(ClassLoader)
     */
    public void setClassLoader(@Nullable ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    public @Nullable LoadListener getLoadListener() {
        return loadListener;
    }

    /**
     * Only used for FXML fallback loader
     *
     * @see FXMLLoader#setLoadListener(LoadListener)
     */
    public void setLoadListener(@Nullable LoadListener loadListener) {
        this.loadListener = loadListener;
    }

    public void setLocation(@Nullable URL location) {
        this.location = location;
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
