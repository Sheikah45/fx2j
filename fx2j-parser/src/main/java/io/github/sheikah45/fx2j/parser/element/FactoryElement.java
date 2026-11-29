package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An element with the {@code fx:factory} attribute, such as
 * {@code <FXCollections fx:factory="observableArrayList">}, which creates the object with a static factory method
 * without parameters.
 *
 * @param factoryClassName the class declaring the factory method, as written in the tag
 * @param factoryMethod    the name of the factory method
 * @param content          the other attributes, the child elements and the inner value of the element
 */
public record FactoryElement(String factoryClassName, String factoryMethod, ElementContent<?, ?> content)
        implements DeclarationElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code factoryClassName} or {@code factoryMethod} is null or blank
     */
    public FactoryElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(factoryClassName)) {
            throw new IllegalArgumentException("factoryClassName cannot be blank or null");
        }

        if (StringUtils.isNullOrBlank(factoryMethod)) {
            throw new IllegalArgumentException("factoryMethod cannot be blank or null");
        }
    }
}
