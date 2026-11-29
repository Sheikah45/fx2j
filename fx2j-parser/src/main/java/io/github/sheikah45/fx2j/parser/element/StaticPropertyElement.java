package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.attribute.AssignableAttribute;
import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;
import io.github.sheikah45.fx2j.parser.property.FxmlProperty;

import java.util.Objects;

/**
 * A static property element, such as {@code <GridPane.rowIndex>}, which sets a static property of the object of the
 * parent element through a static setter of the class defining it. Unlike property elements it has no attributes.
 *
 * @param className the class defining the property, as written before the last dot
 * @param property  the name of the property, after the last dot
 * @param content   the value of the property, as child elements or inner value
 */
public record StaticPropertyElement(String className,
                                    String property,
                                    ElementContent<AssignableAttribute, AssignableElement> content)
        implements FxmlElement, FxmlProperty.Static {
    /**
     * Creates the element.
     *
     * @throws NullPointerException     if {@code content} is null
     * @throws IllegalArgumentException if {@code className} or {@code property} is null or blank
     */
    public StaticPropertyElement {
        Objects.requireNonNull(content, "content cannot be null");
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }
        if (StringUtils.isNullOrBlank(property)) {
            throw new IllegalArgumentException("property cannot be blank or null");
        }
    }
}
