package io.github.sheikah45.fx2j.parser.attribute;

/**
 * An attribute that sets a property or event handler of the object of its element, rather than one with a special
 * meaning in fxml.
 */
sealed public interface CommonAttribute extends FxmlAttribute
        permits AssignableAttribute, StaticPropertyAttribute {}
