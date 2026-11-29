package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

/**
 * The {@code fx:controller} attribute, which names the controller class of the document. It belongs on the root
 * element.
 *
 * @param className the name of the controller class, as written
 */
public record ControllerAttribute(String className) implements SpecialAttribute {
    /**
     * Creates the attribute.
     *
     * @throws IllegalArgumentException if {@code className} is null or blank
     */
    public ControllerAttribute {
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }
    }
}
