package io.github.sheikah45.fx2j.parser.property;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

/**
 * The value of an event handler attribute.
 */
sealed public interface Handler {
    /**
     * An empty attribute value, which ignores the event.
     */
    record Empty() implements Handler {}
    /**
     * Code in the scripting language of the document, run when the event occurs.
     *
     * @param value the code
     */
    record Script(String value) implements Handler {
        /**
         * Creates the handler.
         *
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Script {
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("value cannot be blank or null");
            }
        }
    }
    /**
     * A method of the controller, written as {@code #methodName}.
     *
     * @param name the name of the method, without the {@code #} prefix
     */
    record Method(String name) implements Handler {
        /**
         * Creates the handler.
         *
         * @throws IllegalArgumentException if {@code name} is null or blank
         */
        public Method {
            if (StringUtils.isNullOrBlank(name)) {
                throw new IllegalArgumentException("name cannot be blank or null");
            }
        }
    }
    /**
     * An event handler object of the document, written as {@code $name}.
     *
     * @param value the name of the variable holding the handler, such as an {@code fx:id}, without the {@code $}
     *              prefix
     */
    record Reference(String value) implements Handler {
        /**
         * Creates the handler.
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
