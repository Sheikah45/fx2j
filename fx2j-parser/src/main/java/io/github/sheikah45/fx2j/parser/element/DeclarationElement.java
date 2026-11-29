package io.github.sheikah45.fx2j.parser.element;

/**
 * An element that declares an object by its class, rather than referring to, copying or including one. Only these
 * elements can be the root element of a document.
 */
sealed public interface DeclarationElement extends ClassInstanceElement
        permits InstanceElement, ConstantElement, FactoryElement, RootElement, ValueElement {}
