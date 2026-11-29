package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An element with the {@code fx:value} attribute, such as {@code <Double fx:value="1.0"/>}, which creates the object
 * with the static {@code valueOf(String)} method of the class.
 *
 * @param className the class, as written in the tag
 * @param value     the string passed to {@code valueOf}
 * @param content   the other attributes, the child elements and the inner value of the element
 */
public record ValueElement(String className, String value, ElementContent<?, ?> content) implements
        DeclarationElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} or {@code value} is null
     * @throws IllegalArgumentException if {@code className} is null or blank
     */
    public ValueElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }

        Objects.requireNonNull(value, "value cannot be null");
    }
}
