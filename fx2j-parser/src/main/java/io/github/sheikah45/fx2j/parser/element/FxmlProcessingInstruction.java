package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.util.Objects;

/**
 * A processing instruction outside the root element, such as {@code <?import javafx.scene.control.*?>}.
 */
public sealed interface FxmlProcessingInstruction {
    /**
     * An {@code import} instruction, which makes a class, or all classes of a package, usable by simple name.
     *
     * @param value the fully qualified class name, or the package name followed by {@code .*}
     */
    record Import(String value) implements FxmlProcessingInstruction {
        /**
         * Creates the instruction.
         *
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Import {
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("value cannot be blank or null");
            }
        }
    }
    /**
     * A {@code language} instruction, which sets the scripting language of the document.
     *
     * @param language the name of the scripting language
     */
    record Language(String language) implements FxmlProcessingInstruction {
        /**
         * Creates the instruction.
         *
         * @throws IllegalArgumentException if {@code language} is null or blank
         */
        public Language {
            if (StringUtils.isNullOrBlank(language)) {
                throw new IllegalArgumentException("language cannot be blank or null");
            }
        }
    }
    /**
     * A {@code compile} instruction, which sets whether scripts are compiled.
     *
     * @param enabled false only when the data of the instruction is {@code false}, ignoring case
     */
    record Compile(boolean enabled) implements FxmlProcessingInstruction {}
    /**
     * Any other processing instruction, such as {@code fx2jControllerType}, which names the controller type when there
     * is no {@code fx:controller} attribute.
     *
     * @param name  the target of the instruction
     * @param value the data of the instruction
     */
    record Custom(String name, String value) implements FxmlProcessingInstruction {
        /**
         * Creates the instruction.
         *
         * @throws NullPointerException     if {@code value} is null
         * @throws IllegalArgumentException if {@code name} is null or blank
         */
        public Custom {
            Objects.requireNonNull(value, "value cannot be null");
            if (StringUtils.isNullOrBlank(name)) {
                throw new IllegalArgumentException("name cannot be blank or null");
            }
        }
    }
}
