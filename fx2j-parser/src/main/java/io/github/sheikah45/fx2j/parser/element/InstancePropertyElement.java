package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.attribute.AssignableAttribute;
import io.github.sheikah45.fx2j.parser.property.FxmlProperty;
import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

/**
 * A property element, whose tag starts with a lowercase letter, such as {@code <children>}. It sets the property of
 * the object of the parent element or, for read-only list and map properties, adds to it.
 *
 * @param property the name of the property
 * @param content  the value of the property, as attributes, child elements or inner value
 */
public record InstancePropertyElement(String property,
                                      ElementContent<AssignableAttribute, AssignableElement> content)
        implements AssignableElement, FxmlProperty.Instance {
    /**
     * Creates the element.
     *
     * @throws IllegalArgumentException if {@code property} is null or blank
     */
    public InstancePropertyElement {
        if (StringUtils.isNullOrBlank(property)) {
            throw new IllegalArgumentException("property cannot be blank or null");
        }
    }
}
