import io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
import org.jspecify.annotations.NullMarked;

/**
 * The runtime API for loading fxml files through the builders fx2j generated for them.
 * <p>{@link io.github.sheikah45.fx2j.api.Fx2jLoader} is used in place of {@link javafx.fxml.FXMLLoader}. It finds the
 * generated builders through the {@link Fx2jBuilderFinder} services, and falls back to {@link javafx.fxml.FXMLLoader}
 * when javafx.fxml is available and no builder is found.
 */
@NullMarked
@SuppressWarnings("JavaModuleNaming")
module io.github.sheikah45.fx2j.api {
    requires static org.jspecify;
    requires static javafx.fxml;
    exports io.github.sheikah45.fx2j.api;
    uses Fx2jBuilderFinder;
}