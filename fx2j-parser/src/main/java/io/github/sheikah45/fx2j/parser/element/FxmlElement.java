package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.FxmlFormatUtils;

/**
 * An element of an fxml document.
 */
public sealed interface FxmlElement
        permits AssignableElement, DefineElement, ScriptElement,
        StaticPropertyElement {

    /**
     * Formats the element as fxml, mainly for error messages.
     *
     * @return the element formatted as fxml
     */
    default String toFxml() {
        return FxmlFormatUtils.toElementString(this);
    }
}
