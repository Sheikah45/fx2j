package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

/**
 * The {@code fx:id} attribute, which names the object of its element. The object can then be referenced elsewhere
 * in the document and is injected into the matching field of the controller.
 *
 * @param value the id
 */
public record IdAttribute(String value) implements SpecialAttribute {
    /**
     * Creates the attribute.
     *
     * @throws IllegalArgumentException if {@code value} is null or blank
     */
    public IdAttribute {
        if (StringUtils.isNullOrBlank(value)) {
            throw new IllegalArgumentException("id cannot be blank or null");
        }
    }
}
