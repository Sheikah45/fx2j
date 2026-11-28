package io.github.sheikah45.fx2j.api;

import org.jspecify.annotations.Nullable;

import java.net.URL;

public interface Fx2jBuilderFinder {

    @Nullable Fx2jBuilder<?, ?> findBuilder(@Nullable URL location);

}
