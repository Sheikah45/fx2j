package io.github.sheikah45.fx2j.parser.element;

import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;

import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Objects;

/**
 * The code of an {@code fx:script} element.
 */
public sealed interface ScriptSource {

    /**
     * Returns the charset of the script.
     *
     * @return the charset of the script, UTF-8 when the {@code charset} attribute is missing
     */
    Charset charset();

    /**
     * Code written inside the element.
     *
     * @param value   the code
     * @param charset the charset of the script
     */
    record Inline(String value, Charset charset) implements ScriptSource {
        /**
         * Creates the source.
         *
         * @throws NullPointerException     if {@code charset} is null
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Inline {
            Objects.requireNonNull(charset, "charset cannot be null");
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("source cannot be blank or null");
            }
        }
    }
    /**
     * Code in the file named by the {@code source} attribute.
     *
     * @param source  the script file, as written
     * @param charset the charset of the script file
     */
    record Reference(Path source, Charset charset) implements ScriptSource {
        /**
         * Creates the source.
         *
         * @throws NullPointerException if {@code charset} or {@code source} is null
         */
        public Reference {
            Objects.requireNonNull(charset, "charset cannot be null");
            Objects.requireNonNull(source, "source cannot be null");
        }
    }
}
