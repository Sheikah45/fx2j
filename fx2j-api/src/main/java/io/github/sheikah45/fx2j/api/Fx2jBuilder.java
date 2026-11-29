package io.github.sheikah45.fx2j.api;

import org.jspecify.annotations.Nullable;

import java.util.ResourceBundle;
import java.util.function.Function;

public interface Fx2jBuilder<C, R> {

    void build(@Nullable C providedController, @Nullable R providedRoot, @Nullable ResourceBundle resources,
               @Nullable Function<Class<?>, @Nullable Object> controllerFactory);

    @Nullable C getController();

    @Nullable R getRoot();
}
