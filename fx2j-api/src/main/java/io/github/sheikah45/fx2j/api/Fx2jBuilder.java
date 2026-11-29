package io.github.sheikah45.fx2j.api;

import org.jspecify.annotations.Nullable;

import java.util.ResourceBundle;
import java.util.function.Function;

/**
 * Builds the object graph of one fxml file in plain Java, in place of {@link javafx.fxml.FXMLLoader}. An
 * implementation is generated for every compiled fxml file, and a new instance is used for every load.
 *
 * @param <C> the type of the controller
 * @param <R> the type of the root object
 */
public interface Fx2jBuilder<C, R> {

    /**
     * Builds the object graph. Afterwards {@link #getController()} and {@link #getRoot()} return the results.
     * <p>The controller is the provided controller if there is one, otherwise the one the controller factory
     * creates for the controller type, otherwise a new instance created with the no-arg constructor of the controller
     * type when it has one. The controller's initialize method is called once the graph is built.
     *
     * @param providedController the controller to use, like {@link javafx.fxml.FXMLLoader#setController(Object)}
     * @param providedRoot       the root to use for an fx:root element, like
     *                           {@link javafx.fxml.FXMLLoader#setRoot(Object)}
     * @param resources          the resource bundle that resource references are resolved with
     * @param controllerFactory  creates the controller from its type when no controller is provided. Also passed to
     *                           the builders of included fxml files
     */
    void build(@Nullable C providedController, @Nullable R providedRoot, @Nullable ResourceBundle resources,
               @Nullable Function<Class<?>, @Nullable Object> controllerFactory);

    /**
     * Returns the controller of the last build.
     *
     * @return the controller of the last build. Null before the first build or when there is none
     */
    @Nullable C getController();

    /**
     * Returns the root object of the last build.
     *
     * @return the root object of the last build. Null before the first build
     */
    @Nullable R getRoot();
}
