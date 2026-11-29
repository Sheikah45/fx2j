package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.property.FxmlProperty;
import io.github.sheikah45.fx2j.parser.property.Value;
import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * An attribute that sets a property of the object of its element, such as {@code text="Hello"}.
 *
 * @param property the name of the property
 * @param value    the value of the attribute
 */
public record InstancePropertyAttribute(String property, Value value) implements FxmlProperty.Instance,
        AssignableAttribute {
    /**
     * Creates the attribute.
     *
     * @throws NullPointerException     if {@code value} is null
     * @throws IllegalArgumentException if {@code property} is null or blank
     */
    public InstancePropertyAttribute {
        if (StringUtils.isNullOrBlank(property)) {
            throw new IllegalArgumentException("property cannot be blank or null");
        }
        Objects.requireNonNull(value, "value cannot be null");
    }
}
