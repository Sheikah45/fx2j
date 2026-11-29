package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An element whose tag is a class name, such as {@code <Button>}, which creates the object with a constructor of the
 * class.
 *
 * @param className the class, as written in the tag
 * @param content   the other attributes, the child elements and the inner value of the element
 */
public record InstanceElement(String className, ElementContent<?, ?> content)
        implements DeclarationElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code className} is null or blank
     */
    public InstanceElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }
    }
}
