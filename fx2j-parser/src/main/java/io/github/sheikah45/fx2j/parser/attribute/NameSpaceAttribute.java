package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.net.URI;
import java.util.Objects;

/**
 * An {@code xmlns:prefix} attribute, such as {@code xmlns:fx="http://javafx.com/fxml"}, which declares a namespace
 * prefix.
 *
 * @param namespace the declared prefix, without {@code xmlns:}
 * @param location  the namespace uri
 */
public record NameSpaceAttribute(String namespace, URI location) implements SpecialAttribute {
    /**
     * Creates the attribute.
     *
     * @throws NullPointerException     if {@code location} is null
     * @throws IllegalArgumentException if {@code namespace} is null or blank
     */
    public NameSpaceAttribute {
        Objects.requireNonNull(location, "location cannot be null");
        if (StringUtils.isNullOrBlank(namespace)) {
            throw new IllegalArgumentException("namespace cannot be blank or null");
        }
    }
}
