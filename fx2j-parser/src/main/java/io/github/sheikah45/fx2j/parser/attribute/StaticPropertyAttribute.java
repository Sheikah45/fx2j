package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.property.FxmlProperty;
import io.github.sheikah45.fx2j.parser.property.Value;
import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An attribute that sets a static property, such as {@code GridPane.rowIndex="1"}, through a static setter of the
 * class defining it.
 *
 * @param className the class defining the property, as written before the last dot
 * @param property  the name of the property, after the last dot
 * @param value     the value of the attribute
 */
public record StaticPropertyAttribute(String className, String property, Value value)
        implements CommonAttribute, FxmlProperty.Static {
    /**
     * Creates the attribute.
     *
     * @throws NullPointerException     if {@code value} is null
     * @throws IllegalArgumentException if {@code className} or {@code property} is null or blank
     */
    public StaticPropertyAttribute {
        if (StringUtils.isNullOrBlank(className)) {
            throw new IllegalArgumentException("className cannot be blank or null");
        }
        if (StringUtils.isNullOrBlank(property)) {
            throw new IllegalArgumentException("property cannot be blank or null");
        }
        Objects.requireNonNull(value, "value cannot be null");
    }
}
