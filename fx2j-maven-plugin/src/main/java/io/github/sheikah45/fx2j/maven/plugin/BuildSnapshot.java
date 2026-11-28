package io.github.sheikah45.fx2j.maven.plugin;

import io.github.sheikah45.fx2j.compiler.Fx2jChanges;
import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The inputs of an fx2j compilation as they were when it ran. Maven does not track inputs between builds, so the
 * goal compares the snapshot of the previous build with the current one to find out what changed.
 * <p>
 * Class files are compared by content. Maven recompiles every source of a module when one changes, so timestamps
 * would report every class as changed. Jars are compared by size and modification time, since any change to a jar
 * recompiles every fxml file anyway.
 *
 * @param configuration  the configuration that affects what is generated
 * @param classpathRoots the absolute paths of the classpath entries in order
 * @param jars           the size and modification time of the classpath jars, by absolute path
 * @param classes        the content hash of the class files in classpath directories, by binary class name
 * @param fxmlFiles      the content hash of the fxml files in the fxml directory, by absolute path
 */
record BuildSnapshot(String configuration, List<String> classpathRoots, Map<String, String> jars,
                     Map<String, String> classes, Map<String, String> fxmlFiles) {

    private static final int FORMAT_VERSION = 1;

    BuildSnapshot {
        classpathRoots = List.copyOf(classpathRoots);
        jars = Map.copyOf(jars);
        classes = Map.copyOf(classes);
        fxmlFiles = Map.copyOf(fxmlFiles);
    }

    /**
     * @param configuration the configuration that affects what is generated
     * @param classpath     the classpath entries in order
     * @param fxmlFiles     every fxml file in the fxml directory, whether compiled or only included
     */
    static BuildSnapshot take(String configuration, List<Path> classpath, Collection<Path> fxmlFiles)
            throws IOException {
        Map<String, String> jars = new LinkedHashMap<>();
        Map<String, String> classes = new LinkedHashMap<>();
        for (Path root : classpath) {
            if (Files.isDirectory(root)) {
                hashClassFiles(root, classes);
            } else if (Files.isRegularFile(root)) {
                jars.put(root.toAbsolutePath().toString(),
                         Files.size(root) + ":" + Files.getLastModifiedTime(root).toMillis());
            }
        }

        Map<String, String> fxmlHashes = new LinkedHashMap<>();
        for (Path fxmlFile : fxmlFiles) {
            fxmlHashes.put(fxmlFile.toAbsolutePath().toString(), hash(fxmlFile));
        }

        List<String> classpathRoots = classpath.stream().map(path -> path.toAbsolutePath().toString()).toList();
        return new BuildSnapshot(configuration, classpathRoots, jars, classes, fxmlHashes);
    }

    private static void hashClassFiles(Path root, Map<String, String> classes) throws IOException {
        List<Path> classFiles;
        try (Stream<Path> files = Files.walk(root)) {
            classFiles = files.filter(file -> file.getFileName().toString().endsWith(".class"))
                              .filter(Files::isRegularFile)
                              .toList();
        }

        for (Path classFile : classFiles) {
            String relativePath = root.relativize(classFile).toString().replace(File.separatorChar, '/');
            String className = relativePath.substring(0, relativePath.length() - ".class".length()).replace('/', '.');
            // The first classpath entry that contains a class is the one it is loaded from
            if (!classes.containsKey(className)) {
                classes.put(className, hash(classFile));
            }
        }
    }

    private static String hash(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static @Nullable BuildSnapshot read(Path snapshotFile) {
        if (!Files.isRegularFile(snapshotFile)) {
            return null;
        }

        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(snapshotFile)))) {
            if (input.readInt() != FORMAT_VERSION) {
                return null;
            }

            String configuration = input.readUTF();
            int rootCount = input.readInt();
            List<String> classpathRoots = new ArrayList<>();
            for (int i = 0; i < rootCount; i++) {
                classpathRoots.add(input.readUTF());
            }
            return new BuildSnapshot(configuration, classpathRoots, readMap(input), readMap(input), readMap(input));
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private static Map<String, String> readMap(DataInputStream input) throws IOException {
        int count = input.readInt();
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            map.put(input.readUTF(), input.readUTF());
        }
        return map;
    }

    /**
     * Compares this snapshot with the one of the previous build.
     *
     * @param previous the snapshot of the previous build, or null if there is none
     */
    Fx2jChanges changesSince(@Nullable BuildSnapshot previous) {
        if (previous == null) {
            return new Fx2jChanges.Full("No previous fx2j compilation found");
        }

        if (!configuration.equals(previous.configuration)) {
            return new Fx2jChanges.Full("The fx2j configuration changed");
        }

        if (!classpathRoots.equals(previous.classpathRoots)) {
            return new Fx2jChanges.Full("The classpath entries changed");
        }

        if (!jars.equals(previous.jars)) {
            return new Fx2jChanges.Full("A classpath jar changed");
        }

        Set<String> changedClasses = changedKeys(classes, previous.classes);
        if (changedClasses.stream().anyMatch(name -> name.equals("module-info") || name.endsWith(".module-info"))) {
            return new Fx2jChanges.Full("A module descriptor changed");
        }

        Set<Path> changedFxmlFiles = new HashSet<>();
        changedKeys(fxmlFiles, previous.fxmlFiles).forEach(path -> changedFxmlFiles.add(Path.of(path)));
        return new Fx2jChanges.Incremental(changedFxmlFiles, changedClasses);
    }

    private static Set<String> changedKeys(Map<String, String> current, Map<String, String> previous) {
        Set<String> keys = new HashSet<>(current.keySet());
        keys.addAll(previous.keySet());
        keys.removeIf(key -> current.containsKey(key) && current.get(key).equals(previous.get(key)));
        return keys;
    }

    void write(Path snapshotFile) throws IOException {
        Files.createDirectories(snapshotFile.getParent());
        try (DataOutputStream output = new DataOutputStream(
                new BufferedOutputStream(Files.newOutputStream(snapshotFile)))) {
            output.writeInt(FORMAT_VERSION);
            output.writeUTF(configuration);
            output.writeInt(classpathRoots.size());
            for (String root : classpathRoots) {
                output.writeUTF(root);
            }
            writeMap(output, jars);
            writeMap(output, classes);
            writeMap(output, fxmlFiles);
        }
    }

    private static void writeMap(DataOutputStream output, Map<String, String> map) throws IOException {
        output.writeInt(map.size());
        for (Map.Entry<String, String> entry : map.entrySet()) {
            output.writeUTF(entry.getKey());
            output.writeUTF(entry.getValue());
        }
    }
}
