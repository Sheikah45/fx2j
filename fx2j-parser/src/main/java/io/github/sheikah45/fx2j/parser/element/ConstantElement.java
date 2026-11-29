package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An element with the {@code fx:constant} attribute, such as {@code <Double fx:constant="MAX_VALUE"/>}, which stands
 * for the value of a static field.
 *
 * @param className the class declaring the field, as written in the tag
 * @param member    the name of the field
 * @param content   the other attributes, the child elements and the inner value of the element
 */
public record ConstantElement(String className, String member, ElementContent<?, ?> content)
        implements DeclarationElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code className} or {@code member} is null or blank
     */
    public ConstantElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }

        if (StringUtils.isNullOrBlank(member)) {
            throw new IllegalArgumentException("member cannot be blank or null");
        }
    }
}
