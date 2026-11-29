package io.github.sheikah45.fx2j.parser.element;

/**
 * An element that stands for an object, whether it declares it, refers to it, copies it or includes it from another
 * fxml file.
 */
sealed public interface ClassInstanceElement extends AssignableElement
        permits CopyElement, DeclarationElement, IncludeElement, ReferenceElement {
    /**
     * Returns the content of the element.
     *
     * @return the attributes, the child elements and the inner value of the element, without the attributes that
     * define how the object is obtained
     */
    ElementContent<?, ?> content();
}
