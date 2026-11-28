import io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
import org.jspecify.annotations.NullMarked;

@NullMarked
@SuppressWarnings("JavaModuleNaming")
module io.github.sheikah45.fx2j.api {
    requires static org.jspecify;
    requires static javafx.fxml;
    exports io.github.sheikah45.fx2j.api;
    uses Fx2jBuilderFinder;
}