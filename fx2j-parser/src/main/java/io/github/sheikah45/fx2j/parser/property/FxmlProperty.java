package io.github.sheikah45.fx2j.parser.property;

import io.github.sheikah45.fx2j.parser.attribute.EventHandlerAttribute;
import io.github.sheikah45.fx2j.parser.attribute.InstancePropertyAttribute;
import io.github.sheikah45.fx2j.parser.attribute.StaticPropertyAttribute;
import io.github.sheikah45.fx2j.parser.element.InstancePropertyElement;
import io.github.sheikah45.fx2j.parser.element.StaticPropertyElement;

/**
 * An attribute or element that sets a property or event handler of an object.
 */
public sealed interface FxmlProperty {

    /**
     * A static property, set through a static setter of the class defining it, such as
     * {@code GridPane.setRowIndex}.
     */
    sealed interface Static extends FxmlProperty permits StaticPropertyAttribute, StaticPropertyElement {
        /**
         * Returns the class defining the property.
         *
         * @return the class defining the property, as written
         */
        String className();

        /**
         * Returns the name of the property.
         *
         * @return the name of the property
         */
        String property();
    }

    /**
     * A property of the object of the enclosing element.
     */
    sealed interface Instance extends FxmlProperty
            permits InstancePropertyAttribute, InstancePropertyElement {
        /**
         * Returns the name of the property.
         *
         * @return the name of the property
         */
        String property();
    }

    /**
     * An event handler of the object of the enclosing element.
     */
    sealed interface EventHandler permits EventHandlerAttribute {
        /**
         * Returns what handles the event.
         *
         * @return what handles the event
         */
        Handler handler();

        /**
         * Returns the name of the event handler attribute.
         *
         * @return the name of the attribute, such as {@code onAction}
         */
        String eventName();
    }
}
