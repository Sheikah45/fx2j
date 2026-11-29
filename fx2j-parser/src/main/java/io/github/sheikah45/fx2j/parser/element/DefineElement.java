package io.github.sheikah45.fx2j.parser.element;

import java.util.List;
import java.util.Objects;

/**
 * An {@code fx:define} element, which declares objects outside the object hierarchy so they can be referenced by
 * their {@code fx:id}.
 *
 * @param elements the declared objects, in document order
 */
public record DefineElement(List<ClassInstanceElement> elements) implements FxmlElement {

    /**
     * Creates the element with an unmodifiable copy of the list.
     *
     * @throws NullPointerException if {@code elements} is null
     */
    public DefineElement {
        Objects.requireNonNull(elements, "elements cannot be null");
        elements = List.copyOf(elements);
    }
}
