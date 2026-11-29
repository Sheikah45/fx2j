package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An {@code fx:reference} element, which stands for an existing object of the document.
 *
 * @param source  the {@code fx:id} of the referenced object
 * @param content the other attributes, the child elements and the inner value of the element
 */
public record ReferenceElement(String source, ElementContent<?, ?> content)
        implements ClassInstanceElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code source} is null or blank
     */
    public ReferenceElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(source)) {
            throw new IllegalArgumentException("source cannot be blank or null");
        }
    }
}
