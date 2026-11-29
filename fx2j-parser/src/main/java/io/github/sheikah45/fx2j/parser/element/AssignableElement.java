package io.github.sheikah45.fx2j.parser.element;

/**
 * An element allowed inside a property element: an object, or a nested property element.
 */
sealed public interface AssignableElement extends FxmlElement permits ClassInstanceElement, InstancePropertyElement {}
