package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An {@code fx:copy} element, which creates a copy of an existing object of the document with the copy constructor
 * of its class.
 *
 * @param source  the {@code fx:id} of the copied object
 * @param content the other attributes, the child elements and the inner value of the element
 */
public record CopyElement(String source, ElementContent<?, ?> content) implements ClassInstanceElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code source} is null or blank
     */
    public CopyElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(source)) {
            throw new IllegalArgumentException("source cannot be blank or null");
        }
    }
}
