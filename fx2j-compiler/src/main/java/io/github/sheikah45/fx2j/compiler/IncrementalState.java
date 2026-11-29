package io.github.sheikah45.fx2j.compiler;

import org.jspecify.annotations.Nullable;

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
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the previous execution of {@link Fx2jIncrementalCompiler} produced, so the next execution only has to process the
 * fxml files that changed. Fxml files are identified by their path relative to the fxml resource root, using
 * {@code /} as the separator.
 *
 * @param fxmlRoot       the absolute fxml resource root the keys are relative to
 * @param modular        whether the class loader was modular, which decides the required modules and the
 *                       module-info
 * @param classpathRoots the absolute paths of the classpath entries in order. Changes to the classes in directory
 *                       entries are tracked per class, any other change to the entries recompiles every fxml file
 * @param compiled       the fxml files whose generated builders are on disk, by key
 * @param failed         the keys of the fxml files that failed to compile
 */
record IncrementalState(String fxmlRoot, boolean modular, List<String> classpathRoots,
                        Map<String, CompiledFxml> compiled, Set<String> failed) {

    private static final int FORMAT_VERSION = 2;

    IncrementalState {
        classpathRoots = List.copyOf(classpathRoots);
        compiled = Map.copyOf(compiled);
        failed = Set.copyOf(failed);
    }

    /**
     * Reads the state written by the previous execution.
     *
     * @param stateFile the file the state was written to
     * @param logger    receives the log output when the state cannot be read
     * @return the previous state, or null if there is none or it cannot be used, in which case every fxml file has
     * to be compiled
     */
    static @Nullable IncrementalState read(Path stateFile, Fx2jLogger logger) {
        if (!Files.isRegularFile(stateFile)) {
            return null;
        }

        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(stateFile)))) {
            if (input.readInt() != FORMAT_VERSION) {
                return null;
            }

            String fxmlRoot = input.readUTF();
            boolean modular = input.readBoolean();
            List<String> classpathRoots = List.copyOf(readStrings(input));

            int compiledCount = input.readInt();
            Map<String, CompiledFxml> compiled = new LinkedHashMap<>();
            for (int i = 0; i < compiledCount; i++) {
                String key = input.readUTF();
                String canonicalClassName = input.readUTF();
                Set<String> requiredModules = readStrings(input);
                Set<String> includes = readStrings(input);
                Set<String> classDependencies = readStrings(input);
                compiled.put(key, new CompiledFxml(canonicalClassName, requiredModules, includes, classDependencies));
            }

            Set<String> failed = readStrings(input);
            return new IncrementalState(fxmlRoot, modular, classpathRoots, compiled, failed);
        } catch (IOException | RuntimeException exception) {
            logger.info("Unable to read the incremental state from %s".formatted(stateFile), exception);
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

    /**
     * Writes the state for the next execution.
     *
     * @param stateFile the file to write the state to, replacing any previous state
     * @throws IOException if the state cannot be written
     */
    void write(Path stateFile) throws IOException {
        Files.createDirectories(stateFile.getParent());
        try (DataOutputStream output = new DataOutputStream(
                new BufferedOutputStream(Files.newOutputStream(stateFile)))) {
            output.writeInt(FORMAT_VERSION);
            output.writeUTF(fxmlRoot);
            output.writeBoolean(modular);
            writeStrings(output, classpathRoots);

            output.writeInt(compiled.size());
            for (Map.Entry<String, CompiledFxml> entry : compiled.entrySet()) {
                CompiledFxml compiledFxml = entry.getValue();
                output.writeUTF(entry.getKey());
                output.writeUTF(compiledFxml.canonicalClassName());
                writeStrings(output, compiledFxml.requiredModules());
                writeStrings(output, compiledFxml.includes());
                writeStrings(output, compiledFxml.classDependencies());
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
     * What the previous execution recorded about an fxml file that compiled successfully.
     *
     * @param canonicalClassName the canonical class name of the generated builder
     * @param requiredModules    the modules the generated builder requires
     * @param includes           the keys of every fxml file read through fx:include, including nested includes
     * @param classDependencies  the binary names of the classes in classpath directories the builder depends on, see
     *                           {@link ClassDependencyCollector}
     */
    record CompiledFxml(String canonicalClassName, Set<String> requiredModules, Set<String> includes,
                        Set<String> classDependencies) {
        CompiledFxml {
            requiredModules = Set.copyOf(requiredModules);
            includes = Set.copyOf(includes);
            classDependencies = Set.copyOf(classDependencies);
        }
    }
}
