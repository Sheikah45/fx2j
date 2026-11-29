package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.attribute.FxmlAttribute;
import io.github.sheikah45.fx2j.parser.property.Value;

import java.util.List;
import java.util.Objects;

/**
 * The attributes, child elements and inner value of an element.
 *
 * @param <A>        the type of the attributes
 * @param <E>        the type of the child elements
 * @param attributes the attributes, without those that define how the object of the element is obtained, such as
 *                   {@code fx:value} or the {@code source} of {@code fx:include}
 * @param elements   the child elements, in document order
 * @param value      the value of the last non-blank text inside the element, with whitespace collapsed.
 *                   {@link Value.Empty} when there is no such text
 */
public record ElementContent<A extends FxmlAttribute, E extends FxmlElement>(List<A> attributes,
                                                                             List<E> elements,
                                                                             Value value) {
    /**
     * Creates the content with unmodifiable copies of the lists.
     *
     * @throws NullPointerException if {@code attributes}, {@code elements} or {@code value} is null
     */
    public ElementContent {
        Objects.requireNonNull(attributes, "attributes cannot be null");
        Objects.requireNonNull(elements, "elements cannot be null");
        Objects.requireNonNull(value, "value cannot be null");
        attributes = List.copyOf(attributes);
        elements = List.copyOf(elements);
    }
}
