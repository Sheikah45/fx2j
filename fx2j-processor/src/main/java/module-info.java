import org.jspecify.annotations.NullMarked;

/**
 * Generates the Java source of the fx2j builders for fxml files.
 * <p>{@link io.github.sheikah45.fx2j.processor.FxmlProcessor} generates the builder of one fxml file, and
 * {@link io.github.sheikah45.fx2j.processor.Fx2jProcessor} generates the builder finder, service provider file and
 * module-info.java that let {@link io.github.sheikah45.fx2j.api.Fx2jLoader} find those builders at runtime.
 */
@NullMarked
@SuppressWarnings("JavaModuleNaming")
module io.github.sheikah45.fx2j.processor {
    requires static org.jspecify;
    requires com.squareup.javapoet;
    requires java.compiler;
    requires io.github.sheikah45.fx2j.api;
    requires io.github.sheikah45.fx2j.parser;

    exports io.github.sheikah45.fx2j.processor;
}