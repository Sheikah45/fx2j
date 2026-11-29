package io.github.sheikah45.fx2j.parser.attribute;

import io.github.sheikah45.fx2j.parser.property.FxmlProperty;
import io.github.sheikah45.fx2j.parser.property.Handler;

import java.util.Objects;

/**
 * An attribute whose name starts with {@code on}, such as {@code onAction}, which handles an event of the object of
 * its element. Change listeners of properties, such as {@code onTextChange}, are written the same way.
 *
 * @param eventName the name of the attribute, including the {@code on} prefix
 * @param handler   what handles the event
 */
public record EventHandlerAttribute(String eventName, Handler handler) implements FxmlProperty.EventHandler,
        AssignableAttribute {
    /**
     * Creates the attribute.
     *
     * @throws NullPointerException if {@code eventName} or {@code handler} is null
     */
    public EventHandlerAttribute {
        Objects.requireNonNull(eventName, "eventName cannot be null");
        Objects.requireNonNull(handler, "handler cannot be null");
    }
}
