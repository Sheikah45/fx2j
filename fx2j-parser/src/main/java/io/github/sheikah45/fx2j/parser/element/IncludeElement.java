package io.github.sheikah45.fx2j.parser.element;

import org.jspecify.annotations.Nullable;

import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Objects;

/**
 * An {@code fx:include} element, which stands for the root object of another fxml file.
 *
 * @param source    the included fxml file, as written in the {@code source} attribute. Relative paths are relative to
 *                  the including file and absolute paths to the resource root
 * @param resources the {@code resources} attribute, naming the resource bundle of the included file. Null when the
 *                  included file uses the resources of the including file
 * @param charset   the charset of the included file, UTF-8 when the {@code charset} attribute is missing
 * @param content   the other attributes, the child elements and the inner value of the element
 */
public record IncludeElement(Path source, @Nullable Path resources, Charset charset, ElementContent<?, ?> content)
        implements ClassInstanceElement {
    /**
     * Creates the element.
     *
     * @throws NullPointerException if {@code source}, {@code content} or {@code charset} is null
     */
    public IncludeElement {
        Objects.requireNonNull(source, "source cannot be null");
        Objects.requireNonNull(content, "content cannot be null");
        Objects.requireNonNull(charset, "charset cannot be null");
    }
}
