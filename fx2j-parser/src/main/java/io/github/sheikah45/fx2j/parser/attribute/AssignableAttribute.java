package io.github.sheikah45.fx2j.parser.attribute;

/**
 * An attribute that applies to the object itself rather than through a static setter. These are the only attributes
 * allowed on property elements.
 */
sealed public interface AssignableAttribute extends CommonAttribute
        permits EventHandlerAttribute, InstancePropertyAttribute {}
