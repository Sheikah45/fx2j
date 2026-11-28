import org.jspecify.annotations.NullMarked;

/**
 * The build tool independent incremental compilation of fxml files into fx2j builders, used by the fx2j build plugins.
 */
@NullMarked
@SuppressWarnings("JavaModuleNaming")
module io.github.sheikah45.fx2j.compiler {
    requires static org.jspecify;
    requires io.github.sheikah45.fx2j.processor;

    exports io.github.sheikah45.fx2j.compiler;
}
