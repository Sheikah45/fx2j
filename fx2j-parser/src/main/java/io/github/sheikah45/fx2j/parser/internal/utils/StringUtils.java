package io.github.sheikah45.fx2j.parser.internal.utils;

import org.jspecify.annotations.Nullable;

public final class StringUtils {

    public static boolean isNullOrBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }
}
