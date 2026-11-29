package io.github.sheikah45.fx2j.compiler;

import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Execution(ExecutionMode.CONCURRENT)
public class Fx2jIncrementalCompilerTest {

    private static final String FOO_FXML = """
                                           <?import com.example.Foo?>
                                           <Foo xmlns:fx="http://javafx.com/fxml"/>
                                           """;
    private static final String BAR_FXML = """
                                           <?import com.example.Bar?>
                                           <Bar xmlns:fx="http://javafx.com/fxml"/>
                                           """;
    private static final String BAD_FXML = """
                                           <?import java.lang.Integer?>
                                           <Integer xmlns:fx="http://javafx.com/fxml" fx:value="a"/>
                                           """;

    @TempDir
    private Path tempDirectory;

    private Path fxmlRoot;
    private Path javaSources;
    private Path classes;
    private Path sourceOutput;
    private Path resourceOutput;
    private Path stateFile;
    private RecordingLogger logger;

    @BeforeEach
    public void setup() throws IOException {
        fxmlRoot = tempDirectory.resolve("resources");
        javaSources = tempDirectory.resolve("java");
        classes = Files.createDirectories(tempDirectory.resolve("classes"));
        sourceOutput = tempDirectory.resolve("generated-sources");
        resourceOutput = tempDirectory.resolve("generated-resources");
        stateFile = tempDirectory.resolve("state/incremental-state.bin");
        logger = new RecordingLogger();
    }

    @Test
    public void testFullCompilationGeneratesBuildersFinderAndServiceFile() throws IOException {
        writeFooAndBar();

        Fx2jCompileResult result = compile(new Fx2jChanges.Full("Testing"));

        assertTrue(result.fullCompilation());
        assertFalse(result.modular());
        assertTrue(result.removedClassNames().isEmpty());
        assertEquals(Set.of(builderSource("Foo"), builderSource("Bar"), finderSource()),
                     Set.copyOf(result.writtenSourceFiles()));
        assertTrue(Files.exists(builderSource("Foo")));
        assertTrue(Files.exists(builderSource("Bar")));
        assertEquals("fx2j.builder.Fx2jBuilderFinder", Files.readString(
                resourceOutput.resolve("META-INF/services/io.github.sheikah45.fx2j.api.Fx2jBuilderFinder")));
        assertTrue(Files.exists(stateFile));
        assertTrue(logger.messages().contains("Testing, compiling all fxml files"));
        assertTrue(logger.messages().contains("Compiling all 2 fxml files"));
    }

    private void writeFooAndBar() throws IOException {
        writeJava("com/example/Foo.java", "package com.example; public class Foo {}");
        writeJava("com/example/Bar.java", "package com.example; public class Bar {}");
        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), FOO_FXML);
        writeFile(fxmlRoot.resolve("fxml/bar.fxml"), BAR_FXML);
        compileJava();
    }

    private Fx2jCompileResult compile(Fx2jChanges changes) throws IOException {
        return compile(request(Set.of(), Set.of()), changes);
    }

    private Path builderSource(String name) {
        return sourceOutput.resolve("fx2j/builder/fxml/%sBuilder.java".formatted(name));
    }

    private Path finderSource() {
        return sourceOutput.resolve("fx2j/builder/Fx2jBuilderFinder.java");
    }

    private void writeJava(String relativePath, String content) throws IOException {
        writeFile(javaSources.resolve(relativePath), content);
    }

    private static void writeFile(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private void compileJava() throws IOException {
        List<String> arguments = new ArrayList<>(List.of("-d", classes.toString()));
        try (Stream<Path> files = Files.walk(javaSources)) {
            files.map(Path::toString).filter(string -> string.endsWith(".java")).forEach(arguments::add);
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertEquals(0, compiler.run(null, null, null, arguments.toArray(String[]::new)));
    }

    private Fx2jCompileResult compile(Fx2jCompileRequest request, Fx2jChanges changes) throws IOException {
        return compile(compiler(), request, changes);
    }

    private Fx2jCompileRequest request(Set<String> includes, Set<String> excludes) throws IOException {
        return new Fx2jCompileRequest(fxmlRoot, fxmlFiles(includes, excludes), List.of(classes));
    }

    private Fx2jCompileResult compile(Fx2jIncrementalCompiler compiler, Fx2jCompileRequest request,
                                      Fx2jChanges changes) throws IOException {
        logger.messages().clear();
        return compiler.compile(request, changes);
    }

    private Fx2jIncrementalCompiler compiler() {
        return new Fx2jIncrementalCompiler(sourceOutput, resourceOutput, stateFile, "fx2j.builder", false, false,
                                           logger);
    }

    private List<Path> fxmlFiles(Set<String> includes, Set<String> excludes) throws IOException {
        FxmlFileSelector selector = new FxmlFileSelector(includes, excludes);
        try (Stream<Path> files = Files.walk(fxmlRoot)) {
            return files.filter(Files::isRegularFile).filter(file -> {
                String relativePath = fxmlRoot.relativize(file).toString().replace('\\', '/');
                return selector.isFxmlFile(relativePath) && selector.isCompiled(relativePath);
            }).toList();
        }
    }

    @Test
    public void testFirstIncrementalCompilationCompilesEverything() throws IOException {
        writeFooAndBar();

        Fx2jCompileResult result = compile(incremental(Set.of(), Set.of()));

        assertTrue(result.fullCompilation());
        assertTrue(logger.messages().contains("No usable incremental state found, compiling all fxml files"));
    }

    private Fx2jChanges.Incremental incremental(Set<Path> changedFxmlFiles, Set<String> changedClasses) {
        return new Fx2jChanges.Incremental(changedFxmlFiles, changedClasses);
    }

    @Test
    public void testChangedFxmlFileIsTheOnlyOneProcessed() throws IOException {
        writeFooAndBar();
        compileFully();
        FileTime barModified = Files.getLastModifiedTime(builderSource("Bar"));

        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), FOO_FXML + "<!-- changed -->");
        Fx2jCompileResult result = compile(incremental(Set.of(fxmlRoot.resolve("fxml/foo.fxml")), Set.of()));

        assertFalse(result.fullCompilation());
        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertEquals(Set.of(builderSource("Foo"), finderSource()), Set.copyOf(result.writtenSourceFiles()));
        assertEquals(barModified, Files.getLastModifiedTime(builderSource("Bar")));
    }

    @Test
    public void testNoChangesProcessesNothing() throws IOException {
        writeFooAndBar();
        compileFully();

        Fx2jCompileResult result = compile(incremental(Set.of(), Set.of()));

        assertTrue(logger.messages().contains("Compiling 0 out of 2 fxml files incrementally"));
        assertEquals(List.of(finderSource()), result.writtenSourceFiles());
    }

    @Test
    public void testIncrementalOutputMatchesFullOutput() throws IOException {
        writeFooAndBar();
        compileFully();
        writeFile(fxmlRoot.resolve("fxml/baz.fxml"), FOO_FXML);
        compile(incremental(Set.of(fxmlRoot.resolve("fxml/baz.fxml")), Set.of()));
        String incrementalFinder = Files.readString(finderSource());

        compile(new Fx2jChanges.Full(""));

        assertEquals(Files.readString(finderSource()), incrementalFinder);
    }

    @Test
    public void testRemovedFxmlFileRemovesItsBuilder() throws IOException {
        writeFooAndBar();
        compileFully();

        Files.delete(fxmlRoot.resolve("fxml/bar.fxml"));
        Fx2jCompileResult result = compile(incremental(Set.of(fxmlRoot.resolve("fxml/bar.fxml")), Set.of()));

        assertEquals(Set.of("fx2j.builder.fxml.BarBuilder"), result.removedClassNames());
        assertFalse(Files.exists(builderSource("Bar")));
        assertFalse(Files.readString(finderSource()).contains("BarBuilder"));
    }

    @Test
    public void testAddedFxmlFileIsCompiled() throws IOException {
        writeFooAndBar();
        compileFully();

        writeFile(fxmlRoot.resolve("fxml/baz.fxml"), FOO_FXML);
        compile(incremental(Set.of(fxmlRoot.resolve("fxml/baz.fxml")), Set.of()));

        assertTrue(logger.messages().contains("Compiling 1 out of 3 fxml files incrementally"));
        assertTrue(Files.exists(builderSource("Baz")));
        assertTrue(Files.readString(finderSource()).contains("BazBuilder"));
    }

    @Test
    public void testChangedIncludeReprocessesTheIncludingFile() throws IOException {
        writeIncludes();
        compileFully();

        writeFile(fxmlRoot.resolve("fxml/include/child.fxml"), childFxml("Button"));
        compile(incremental(Set.of(fxmlRoot.resolve("fxml/include/child.fxml")), Set.of()));

        assertTrue(logger.messages().contains("Compiling 2 out of 3 fxml files incrementally"));
        assertTrue(Files.readString(includeBuilderSource("Parent")).contains("Button button0 ="));
    }

    @Test
    public void testChangedNestedIncludeReprocessesTheIncludingFiles() throws IOException {
        writeIncludes();
        writeFile(fxmlRoot.resolve("fxml/include/grandparent.fxml"), parentFxml("parent.fxml"));
        compileFully();

        writeFile(fxmlRoot.resolve("fxml/include/child.fxml"), childFxml("Button"));
        compile(incremental(Set.of(fxmlRoot.resolve("fxml/include/child.fxml")), Set.of()));

        assertTrue(logger.messages().contains("Compiling 3 out of 4 fxml files incrementally"));
    }

    private void compileFully() throws IOException {
        compile(new Fx2jChanges.Full(""));
    }

    private void writeIncludes() throws IOException {
        writeFile(fxmlRoot.resolve("fxml/include/parent.fxml"), parentFxml("child.fxml"));
        writeFile(fxmlRoot.resolve("fxml/include/child.fxml"), childFxml("Label"));
        writeFile(fxmlRoot.resolve("fxml/other.fxml"), childFxml("Label"));
    }

    private Path includeBuilderSource(String name) {
        return sourceOutput.resolve("fx2j/builder/fxml/include/%sBuilder.java".formatted(name));
    }

    private static String childFxml(String control) {
        return """
               <?import javafx.scene.control.%1$s?>
               <%1$s xmlns:fx="http://javafx.com/fxml"/>
               """.formatted(control);
    }

    private static String parentFxml(String includedFile) {
        return """
               <?import javafx.scene.layout.VBox?>
               <VBox xmlns:fx="http://javafx.com/fxml">
                   <children>
                       <fx:include source="%s"/>
                   </children>
               </VBox>
               """.formatted(includedFile);
    }

    @Test
    public void testNonStrictFailureSkipsTheFile() throws IOException {
        writeFooAndBar();
        writeFile(fxmlRoot.resolve("fxml/bad.fxml"), BAD_FXML);

        compileFully();

        assertFalse(Files.exists(builderSource("Bad")));
        assertTrue(Files.exists(builderSource("Foo")));
        assertTrue(logger.messages().stream().anyMatch(message -> message.startsWith("Failed to compile")));
        assertTrue(logger.messages().contains("2 out of 3 files compiled"));
    }

    @Test
    public void testChangedIncludeThatIsNotCompiledReprocessesTheIncludingFile() throws IOException {
        writeIncludes();
        Fx2jCompileRequest request = request(Set.of(), Set.of("fxml/include/child.fxml"));
        compile(request, new Fx2jChanges.Full(""));
        assertFalse(Files.exists(includeBuilderSource("Child")));

        writeFile(fxmlRoot.resolve("fxml/include/child.fxml"), childFxml("Button"));
        compile(request, incremental(Set.of(fxmlRoot.resolve("fxml/include/child.fxml")), Set.of()));

        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertTrue(Files.readString(includeBuilderSource("Parent")).contains("Button button0 ="));
    }

    @Test
    public void testOnlyFailuresProduceNoOutputs() throws IOException {
        writeFile(fxmlRoot.resolve("fxml/bad.fxml"), BAD_FXML);

        compileFully();

        assertFalse(Files.exists(builderSource("Bad")));
        assertFalse(Files.exists(finderSource()));
        assertFalse(Files.exists(
                resourceOutput.resolve("META-INF/services/io.github.sheikah45.fx2j.api.Fx2jBuilderFinder")));
    }

    @Test
    public void testFailedFilesAreRetried() throws IOException {
        writeFooAndBar();
        writeFile(fxmlRoot.resolve("fxml/bad.fxml"), BAD_FXML);
        compileFully();

        compile(incremental(Set.of(), Set.of()));

        assertTrue(logger.messages().contains("Compiling 1 out of 3 fxml files incrementally"));
    }

    @Test
    public void testStrictFailureLeavesOutputsAndStateUntouched() throws IOException {
        writeFooAndBar();
        compileFully();
        byte[] state = Files.readAllBytes(stateFile);
        FileTime fooModified = Files.getLastModifiedTime(builderSource("Foo"));

        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), BAD_FXML);
        Fx2jIncrementalCompiler strictCompiler = new Fx2jIncrementalCompiler(sourceOutput, resourceOutput, stateFile,
                                                                             "fx2j.builder", true, false, logger);
        assertThrows(Fx2jCompilationException.class, () -> strictCompiler.compile(
                request(Set.of(), Set.of()), incremental(Set.of(fxmlRoot.resolve("fxml/foo.fxml")), Set.of())));

        assertArrayEquals(state, Files.readAllBytes(stateFile));
        assertEquals(fooModified, Files.getLastModifiedTime(builderSource("Foo")));
    }

    @Test
    public void testClassNameCollisionFailsWithoutTouchingOutputs() throws IOException {
        writeFooAndBar();
        compileFully();
        byte[] state = Files.readAllBytes(stateFile);

        writeFile(fxmlRoot.resolve("fxml/file-1.fxml"), FOO_FXML);
        writeFile(fxmlRoot.resolve("fxml/file_1.fxml"), FOO_FXML);
        Fx2jClassNameCollisionException exception = assertThrows(Fx2jClassNameCollisionException.class, () -> compile(
                incremental(Set.of(fxmlRoot.resolve("fxml/file-1.fxml"), fxmlRoot.resolve("fxml/file_1.fxml")),
                            Set.of())));

        assertTrue(exception.getMessage().contains("fxml/file-1.fxml"));
        assertTrue(exception.getMessage().contains("fxml/file_1.fxml"));
        assertArrayEquals(state, Files.readAllBytes(stateFile));
        assertFalse(Files.exists(builderSource("File1")));
    }

    @Test
    public void testChangedClassReprocessesTheFilesUsingIt() throws IOException {
        writeFooAndBar();
        compileFully();

        compile(incremental(Set.of(), Set.of("com.example.Foo")));

        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
    }

    @Test
    public void testChangedSuperclassReprocessesTheFilesUsingSubclasses() throws IOException {
        writeJava("com/example/Base.java", "package com.example; public class Base {}");
        writeJava("com/example/Foo.java", "package com.example; public class Foo extends Base {}");
        writeJava("com/example/Bar.java", "package com.example; public class Bar {}");
        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), FOO_FXML);
        writeFile(fxmlRoot.resolve("fxml/bar.fxml"), BAR_FXML);
        compileJava();
        compileFully();

        compile(incremental(Set.of(), Set.of("com.example.Base")));

        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
    }

    @Test
    public void testChangedPropertyTypeReprocessesTheFilesUsingIt() throws IOException {
        writeJava("com/example/Shade.java", "package com.example; public enum Shade { LIGHT }");
        writeJava("com/example/Foo.java", """
                                          package com.example;
                                          public class Foo {
                                              private Shade shade;
                                              public Shade getShade() { return shade; }
                                              public void setShade(Shade shade) { this.shade = shade; }
                                          }
                                          """);
        writeJava("com/example/Bar.java", "package com.example; public class Bar {}");
        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), """
                                                     <?import com.example.Foo?>
                                                     <Foo xmlns:fx="http://javafx.com/fxml" shade="LIGHT"/>
                                                     """);
        writeFile(fxmlRoot.resolve("fxml/bar.fxml"), BAR_FXML);
        compileJava();
        compileFully();

        compile(incremental(Set.of(), Set.of("com.example.Shade")));

        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
    }

    @Test
    public void testChangedUnrelatedClassReprocessesNothing() throws IOException {
        writeFooAndBar();
        compileFully();

        compile(incremental(Set.of(), Set.of("com.example.Unused")));

        assertTrue(logger.messages().contains("Compiling 0 out of 2 fxml files incrementally"));
    }

    @Test
    public void testAddedClassWithALookedUpNameReprocessesTheFilesThatLookedItUp() throws IOException {
        writeFooAndBar();
        // The wildcard import means `Foo` is first looked up in the unnamed package
        writeFile(fxmlRoot.resolve("fxml/foo.fxml"), """
                                                     <?import com.example.*?>
                                                     <Foo xmlns:fx="http://javafx.com/fxml"/>
                                                     """);
        compileJava();
        compileFully();

        compile(incremental(Set.of(), Set.of("Foo")));

        assertTrue(logger.messages().contains("Compiling 1 out of 2 fxml files incrementally"));
    }

    @Test
    public void testChangedClasspathEntriesCompileEverything() throws IOException {
        writeFooAndBar();
        compileFully();

        Path otherClasses = Files.createDirectories(tempDirectory.resolve("other-classes"));
        Fx2jCompileRequest request = new Fx2jCompileRequest(fxmlRoot, fxmlFiles(Set.of(), Set.of()),
                                                            List.of(classes, otherClasses));
        Fx2jCompileResult result = compile(request, incremental(Set.of(), Set.of()));

        assertTrue(result.fullCompilation());
        assertTrue(logger.messages().contains("The classpath entries changed, compiling all fxml files"));
    }

    @Test
    public void testChangedFxmlRootCompilesEverything() throws IOException {
        writeFooAndBar();
        compileFully();

        Path otherRoot = tempDirectory.resolve("other-resources");
        writeFile(otherRoot.resolve("fxml/foo.fxml"), FOO_FXML);
        Fx2jCompileRequest request = new Fx2jCompileRequest(otherRoot, List.of(otherRoot.resolve("fxml/foo.fxml")),
                                                            List.of(classes));
        Fx2jCompileResult result = compile(request, incremental(Set.of(), Set.of()));

        assertTrue(result.fullCompilation());
        assertTrue(logger.messages().contains("The fxml resource directory changed, compiling all fxml files"));
        assertFalse(Files.exists(builderSource("Bar")));
    }

    @Test
    public void testMissingGeneratedSourcesCompileEverything() throws IOException {
        writeFooAndBar();
        compileFully();

        Files.delete(builderSource("Foo"));
        Fx2jCompileResult result = compile(incremental(Set.of(), Set.of()));

        assertTrue(result.fullCompilation());
        assertTrue(logger.messages().contains("Generated sources are missing, compiling all fxml files"));
        assertTrue(Files.exists(builderSource("Foo")));
    }

    @Test
    public void testUnreadableStateCompilesEverything() throws IOException {
        writeFooAndBar();
        compileFully();

        Files.writeString(stateFile, "corrupt");
        Fx2jCompileResult result = compile(incremental(Set.of(), Set.of()));

        assertTrue(result.fullCompilation());
        assertTrue(logger.messages().contains("No usable incremental state found, compiling all fxml files"));
    }

    @Test
    public void testFullCompilationRemovesStaleOutputs() throws IOException {
        writeFooAndBar();
        compileFully();
        writeFile(sourceOutput.resolve("stale/Stale.java"), "class Stale {}");

        Fx2jCompileResult result = compile(new Fx2jChanges.Full(""));

        assertFalse(Files.exists(sourceOutput.resolve("stale/Stale.java")));
        assertTrue(result.removedClassNames().contains("stale.Stale"));
    }

    @Test
    public void testModularClasspathGeneratesModuleInfo() throws IOException {
        writeModularFooAndBar();

        Fx2jCompileResult result = compile(modularCompiler(), request(Set.of(), Set.of()),
                                           new Fx2jChanges.Full(""));

        assertTrue(result.modular());
        assertTrue(result.writtenSourceFiles().contains(sourceOutput.resolve("module-info.java")));
        String moduleInfo = Files.readString(sourceOutput.resolve("module-info.java"));
        assertTrue(moduleInfo.contains("module fx2j.builder"), moduleInfo);
        assertTrue(moduleInfo.contains("requires app;"), moduleInfo);
        assertTrue(moduleInfo.contains("provides io.github.sheikah45.fx2j.api.Fx2jBuilderFinder"), moduleInfo);
    }

    private void writeModularFooAndBar() throws IOException {
        writeJava("module-info.java", "module app { exports com.example; }");
        writeFooAndBar();
    }

    private Fx2jIncrementalCompiler modularCompiler() {
        return new Fx2jIncrementalCompiler(sourceOutput, resourceOutput, stateFile, "fx2j.builder", false, true,
                                           logger);
    }

    @Test
    public void testModularizationChangeCompilesEverything() throws IOException {
        writeModularFooAndBar();
        compile(modularCompiler(), request(Set.of(), Set.of()), new Fx2jChanges.Full(""));

        Fx2jCompileResult result = compile(incremental(Set.of(fxmlRoot.resolve("fxml/foo.fxml")), Set.of()));

        assertTrue(result.fullCompilation());
        assertFalse(result.modular());
        assertTrue(logger.messages()
                         .contains("Modularization changed since the previous execution, compiling all fxml files"));
        assertFalse(Files.exists(sourceOutput.resolve("module-info.java")));
    }

    @NullMarked
    private record RecordingLogger(List<String> messages) implements Fx2jLogger {

        RecordingLogger() {
            this(new ArrayList<>());
        }

        @Override
        public void debug(String message) {}

        @Override
        public void debug(String message, Throwable throwable) {}

        @Override
        public void info(String message) {
            messages.add(message);
        }

        @Override
        public void info(String message, Throwable throwable) {
            messages.add(message);
        }

        @Override
        public void warn(String message) {
            messages.add(message);
        }
    }
}
