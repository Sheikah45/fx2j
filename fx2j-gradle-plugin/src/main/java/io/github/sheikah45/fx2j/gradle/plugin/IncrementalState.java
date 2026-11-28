package io.github.sheikah45.fx2j.gradle.plugin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the previous execution of {@link CompileFx2jTask} produced, so the next execution only has to process the
 * fxml files that changed. Fxml files are identified by their path relative to the fxml resource root, using
 * {@code /} as the separator.
 *
 * @param fxmlRoot the absolute fxml resource root the keys are relative to
 * @param modular  whether the class loader was modular, which decides the required modules and the module-info
 * @param compiled the fxml files whose generated builders are on disk, by key
 * @param failed   the keys of the fxml files that failed to compile
 */
record IncrementalState(String fxmlRoot, boolean modular, Map<String, CompiledFxml> compiled, Set<String> failed) {

    private static final Logger LOGGER = LoggerFactory.getLogger(IncrementalState.class);
    private static final int FORMAT_VERSION = 1;

    IncrementalState {
        compiled = Map.copyOf(compiled);
        failed = Set.copyOf(failed);
    }

    /**
     * Reads the state written by the previous execution.
     *
     * @return the previous state, or null if there is none or it cannot be used, in which case every fxml file has
     * to be compiled
     */
    static IncrementalState read(Path stateFile) {
        if (!Files.isRegularFile(stateFile)) {
            return null;
        }

        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(stateFile)))) {
            if (input.readInt() != FORMAT_VERSION) {
                return null;
            }

            String fxmlRoot = input.readUTF();
            boolean modular = input.readBoolean();

            int compiledCount = input.readInt();
            Map<String, CompiledFxml> compiled = new LinkedHashMap<>();
            for (int i = 0; i < compiledCount; i++) {
                String key = input.readUTF();
                String canonicalClassName = input.readUTF();
                Set<String> requiredModules = readStrings(input);
                Set<String> includes = readStrings(input);
                compiled.put(key, new CompiledFxml(canonicalClassName, requiredModules, includes));
            }

            Set<String> failed = readStrings(input);
            return new IncrementalState(fxmlRoot, modular, compiled, failed);
        } catch (IOException | RuntimeException exception) {
            LOGGER.info("Unable to read the incremental state from {}", stateFile, exception);
            return null;
        }
    }

    private static Set<String> readStrings(DataInputStream input) throws IOException {
        int count = input.readInt();
        Set<String> strings = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            strings.add(input.readUTF());
        }
        return strings;
    }

    void write(Path stateFile) throws IOException {
        Files.createDirectories(stateFile.getParent());
        try (DataOutputStream output = new DataOutputStream(
                new BufferedOutputStream(Files.newOutputStream(stateFile)))) {
            output.writeInt(FORMAT_VERSION);
            output.writeUTF(fxmlRoot);
            output.writeBoolean(modular);

            output.writeInt(compiled.size());
            for (Map.Entry<String, CompiledFxml> entry : compiled.entrySet()) {
                CompiledFxml compiledFxml = entry.getValue();
                output.writeUTF(entry.getKey());
                output.writeUTF(compiledFxml.canonicalClassName());
                writeStrings(output, compiledFxml.requiredModules());
                writeStrings(output, compiledFxml.includes());
            }

            writeStrings(output, failed);
        }
    }

    private static void writeStrings(DataOutputStream output, Collection<String> strings) throws IOException {
        output.writeInt(strings.size());
        for (String string : strings) {
            output.writeUTF(string);
        }
    }

    /**
     * @param canonicalClassName the canonical class name of the generated builder
     * @param requiredModules    the modules the generated builder requires
     * @param includes           the keys of every fxml file read through fx:include, including nested includes
     */
    record CompiledFxml(String canonicalClassName, Set<String> requiredModules, Set<String> includes) {
        CompiledFxml {
            requiredModules = Set.copyOf(requiredModules);
            includes = Set.copyOf(includes);
        }
    }
}
