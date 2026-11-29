package io.github.sheikah45.fx2j.parser.attribute;

/**
 * An attribute with a special meaning in fxml: {@code fx:id}, {@code fx:controller} or a namespace declaration.
 */
sealed public interface SpecialAttribute extends FxmlAttribute
        permits ControllerAttribute, DefaultNameSpaceAttribute, IdAttribute, NameSpaceAttribute {}
