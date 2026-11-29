package io.github.sheikah45.fx2j.parser.attribute;

import java.net.URI;
import java.util.Objects;

/**
 * An {@code xmlns} attribute, which declares the default namespace of the element and its descendants.
 *
 * @param location the namespace uri
 */
public record DefaultNameSpaceAttribute(URI location) implements SpecialAttribute {
    /**
     * Creates the attribute.
     *
     * @throws NullPointerException if {@code location} is null
     */
    public DefaultNameSpaceAttribute {
        Objects.requireNonNull(location, "location cannot be null");
    }
}
