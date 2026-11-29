package io.github.sheikah45.fx2j.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Execution(ExecutionMode.CONCURRENT)
public class FxmlFileSelectorTest {

    @Test
    public void testOnlyFxmlFilesAreFxmlFiles() {
        FxmlFileSelector selector = new FxmlFileSelector(Set.of(), Set.of());

        assertTrue(selector.isFxmlFile("view/main.fxml"));
        assertFalse(selector.isFxmlFile("view/main.css"));
        assertFalse(selector.isFxmlFile("view/main.fxml.bak"));
    }

    @Test
    public void testEverythingIsCompiledWithoutPatterns() {
        FxmlFileSelector selector = new FxmlFileSelector(Set.of(), Set.of());

        assertTrue(selector.isCompiled("main.fxml"));
        assertTrue(selector.isCompiled("view/nested/main.fxml"));
    }

    @Test
    public void testOnlyIncludedFilesAreCompiled() {
        FxmlFileSelector selector = new FxmlFileSelector(Set.of("view/*.fxml"), Set.of());

        assertTrue(selector.isCompiled("view/main.fxml"));
        assertFalse(selector.isCompiled("view/nested/main.fxml"));
        assertFalse(selector.isCompiled("other/main.fxml"));
    }

    @Test
    public void testExcludedFilesAreNotCompiled() {
        FxmlFileSelector selector = new FxmlFileSelector(Set.of(), Set.of("view/**"));

        assertFalse(selector.isCompiled("view/nested/main.fxml"));
        assertTrue(selector.isCompiled("other/main.fxml"));
    }

    @Test
    public void testExcludesWinOverIncludes() {
        FxmlFileSelector selector = new FxmlFileSelector(Set.of("view/**"), Set.of("view/internal/**"));

        assertTrue(selector.isCompiled("view/public/main.fxml"));
        assertFalse(selector.isCompiled("view/internal/main.fxml"));
    }
}
