package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An {@code fx:root} element, which stands for a root object that is created elsewhere and passed to the builder, as
 * custom controls loading their own fxml file do.
 *
 * @param type    the class of the root object, as written in the {@code type} attribute. {@code java.lang.Object}
 *                when the attribute is missing
 * @param content the other attributes, the child elements and the inner value of the element
 */
public record RootElement(String type, ElementContent<?, ?> content) implements DeclarationElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code type} is null or blank
     */
    public RootElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(type)) {
            throw new IllegalArgumentException("type cannot be blank or null");
        }
    }
}
