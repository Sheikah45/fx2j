package io.github.sheikah45.fx2j.parser.element;

import java.util.Objects;

/**
 * An {@code fx:script} element, with code in the language set by the {@code language} processing instruction.
 *
 * @param source where the code of the script is
 */
public record ScriptElement(ScriptSource source) implements FxmlElement {

    /**
     * Creates the element.
     *
     * @throws NullPointerException if {@code source} is null
     */
    public ScriptElement {
        Objects.requireNonNull(source, "source cannot be null");
    }
}
