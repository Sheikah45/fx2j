package io.github.sheikah45.fx2j.parser;

import io.github.sheikah45.fx2j.parser.element.DeclarationElement;
import io.github.sheikah45.fx2j.parser.element.FxmlProcessingInstruction;

import java.util.List;
import java.util.Objects;

/**
 * The contents of a parsed fxml file.
 *
 * @param rootNode                   the root element, which declares the object the fxml file builds
 * @param rootProcessingInstructions the processing instructions outside the root element, in document order
 */
public record FxmlComponents(DeclarationElement rootNode, List<FxmlProcessingInstruction> rootProcessingInstructions) {
    /**
     * Creates the components with an unmodifiable copy of the list.
     *
     * @throws NullPointerException if {@code rootNode} or {@code rootProcessingInstructions} is null
     */
    public FxmlComponents {
        Objects.requireNonNull(rootNode, "rootNode cannot be null");
        Objects.requireNonNull(rootProcessingInstructions, "rootProcessingInstructions cannot be null");
        rootProcessingInstructions = List.copyOf(rootProcessingInstructions);
    }
}
