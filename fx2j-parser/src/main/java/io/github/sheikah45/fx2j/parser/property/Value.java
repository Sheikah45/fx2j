package io.github.sheikah45.fx2j.parser.property;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.nio.file.Path;
import java.util.Objects;

/**
 * The value of a property attribute, or of the text inside an element. Its prefix determines its kind:
 * {@code @} for a location, {@code %} for a resource, {@code ${...}} for a bind expression and {@code $} for a
 * reference. Any other text is a literal, and a leading backslash escapes these prefixes.
 */
sealed public interface Value
        permits BindExpression, Value.Empty, Value.Literal, Value.Location, Value.Reference, Value.Resource {

    /**
     * The absence of a value, for an element without inner text.
     */
    record Empty() implements Value {}
    /**
     * Text that is converted to the type of the property, such as {@code 10} or {@code Hello}.
     *
     * @param value the text, without a leading escaping backslash
     */
    record Literal(String value) implements Value {}
    /**
     * A location, written as {@code @path}, which is relative to the fxml file unless it starts with a slash.
     *
     * @param value the path, without the {@code @} prefix
     */
    record Location(Path value) implements Value {
        /**
         * Creates the value.
         *
         * @throws NullPointerException if {@code value} is null
         */
        public Location {
            Objects.requireNonNull(value, "location cannot be null");
        }
    }
    /**
     * A key of the resource bundle, written as {@code %key}.
     *
     * @param value the key, without the {@code %} prefix
     */
    record Resource(String value) implements Value {
        /**
         * Creates the value.
         *
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Resource {
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("value cannot be blank or null");
            }
        }
    }
    /**
     * A variable of the document, such as an object with an {@code fx:id}, written as {@code $name}.
     *
     * @param value the name of the variable, without the {@code $} prefix
     */
    record Reference(String value) implements Value {
        /**
         * Creates the value.
         *
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Reference {
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("value cannot be blank or null");
            }
        }
    }
}
