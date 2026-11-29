import org.jspecify.annotations.NullMarked;

/**
 * Parses fxml files into an immutable model of their elements, attributes, property values and processing
 * instructions. Class names are kept as written, so no class referenced by the fxml file has to be loaded.
 * <p>
 * {@link io.github.sheikah45.fx2j.parser.FxmlParser} is the entry point. The elements are in
 * {@link io.github.sheikah45.fx2j.parser.element}, the attributes in
 * {@link io.github.sheikah45.fx2j.parser.attribute} and the values of properties, event handlers and bind expressions
 * in {@link io.github.sheikah45.fx2j.parser.property}.
 */
@NullMarked
@SuppressWarnings("JavaModuleNaming")
module io.github.sheikah45.fx2j.parser {
    requires static org.jspecify;
    requires java.xml;
    requires org.antlr.antlr4.runtime;

    exports io.github.sheikah45.fx2j.parser;
    exports io.github.sheikah45.fx2j.parser.attribute;
    exports io.github.sheikah45.fx2j.parser.element;
    exports io.github.sheikah45.fx2j.parser.property;
}