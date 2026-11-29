package io.github.sheikah45.fx2j.compiler;

import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Execution(ExecutionMode.CONCURRENT)
public class ClassDependencyCollectorTest {

    @TempDir
    private Path tempDirectory;

    private Path classes;
    private RecordingLogger logger;
    private URLClassLoader classLoader;

    @BeforeEach
    public void setup() throws IOException {
        classes = Files.createDirectories(tempDirectory.resolve("classes"));
        logger = new RecordingLogger();
    }

    @AfterEach
    public void tearDown() throws IOException {
        if (classLoader != null) {
            classLoader.close();
        }
    }

    @Test
    public void testLookedUpClassNamesAreRecordedAsTheyAre() {
        Set<String> dependencies = collector().collect(List.of(), List.of("com.example.Missing", "Unqualified"));

        assertEquals(Set.of("com.example.Missing", "Unqualified"), dependencies);
    }

    private ClassDependencyCollector collector() {
        return new ClassDependencyCollector(List.of(classes), logger);
    }

    @Test
    public void testClassesOutsideTheClassDirectoriesAreNotRecorded() {
        Set<String> dependencies = collector().collect(List.of(String.class, List.class, int.class, int[].class),
                                                       List.of());

        assertEquals(Set.of(), dependencies);
    }

    @Test
    public void testUnrelatedClassesAreNotRecorded() throws Exception {
        compileJava(Map.of("com/example/Root.java", "package com.example; public class Root {}",
                           "com/example/Unrelated.java", "package com.example; public class Unrelated {}"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of());

        assertEquals(Set.of("com.example.Root"), dependencies);
    }

    private void compileJava(Map<String, String> sources) throws IOException {
        compileJava(classes, List.of(), sources);
    }

    private Class<?> load(String className) throws IOException, ClassNotFoundException {
        if (classLoader == null) {
            classLoader = new URLClassLoader(new URL[]{classes.toUri().toURL()});
        }
        return Class.forName(className, false, classLoader);
    }

    private void compileJava(Path output, List<Path> classpath, Map<String, String> sources) throws IOException {
        Path sourceRoot = Files.createTempDirectory(tempDirectory, "java");
        List<String> arguments = new ArrayList<>(List.of("-d", output.toString()));
        if (!classpath.isEmpty()) {
            arguments.add("-cp");
            arguments.add(String.join(File.pathSeparator, classpath.stream().map(Path::toString).toList()));
        }
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = sourceRoot.resolve(source.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, source.getValue());
            arguments.add(file.toString());
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertEquals(0, compiler.run(null, null, null, arguments.toArray(String[]::new)));
    }

    @Test
    public void testSupertypesAreFollowed() throws Exception {
        compileJava(Map.of("com/example/Root.java",
                           "package com.example; public class Root extends Base implements Iface {}",
                           "com/example/Base.java", "package com.example; public class Base extends BaseBase {}",
                           "com/example/BaseBase.java", "package com.example; public class BaseBase {}",
                           "com/example/Iface.java", "package com.example; public interface Iface {}"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of());

        assertEquals(Set.of("com.example.Root", "com.example.Base", "com.example.BaseBase", "com.example.Iface"),
                     dependencies);
    }

    @Test
    public void testMemberSignaturesAreFollowed() throws Exception {
        compileJava(Map.of("com/example/Root.java", """
                                                    package com.example;
                                                    public class Root {
                                                        private FieldType field;
                                                        public Root(CtorParam param) {}
                                                        public ReturnType method(MethodParam param) { return null; }
                                                    }
                                                    """,
                           "com/example/FieldType.java", "package com.example; public class FieldType {}",
                           "com/example/CtorParam.java", "package com.example; public class CtorParam {}",
                           "com/example/ReturnType.java", "package com.example; public class ReturnType {}",
                           "com/example/MethodParam.java", "package com.example; public class MethodParam {}"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of());

        assertEquals(Set.of("com.example.Root", "com.example.FieldType", "com.example.CtorParam",
                            "com.example.ReturnType", "com.example.MethodParam"), dependencies);
    }

    @Test
    public void testGenericTypesAreFollowed() throws Exception {
        compileJava(Map.of("com/example/Root.java", """
                                                    package com.example;
                                                    import java.util.List;
                                                    public class Root<T extends ClassBound> {
                                                        private List<? extends Upper> upper;
                                                        private List<? super Lower> lower;
                                                        private List<ArrayElement>[] array;
                                                        private Owner<OwnerArgument>.Inner<InnerArgument> nested;
                                                        public <M extends MethodBound> void method() {}
                                                    }
                                                    """,
                           "com/example/Owner.java", """
                                                     package com.example;
                                                     public class Owner<O> {
                                                         public class Inner<I> {}
                                                     }
                                                     """,
                           "com/example/ClassBound.java", "package com.example; public class ClassBound {}",
                           "com/example/Upper.java", "package com.example; public class Upper {}",
                           "com/example/Lower.java", "package com.example; public class Lower {}",
                           "com/example/ArrayElement.java", "package com.example; public class ArrayElement {}",
                           "com/example/OwnerArgument.java", "package com.example; public class OwnerArgument {}",
                           "com/example/InnerArgument.java", "package com.example; public class InnerArgument {}",
                           "com/example/MethodBound.java", "package com.example; public class MethodBound {}"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of());

        assertEquals(Set.of("com.example.Root", "com.example.ClassBound", "com.example.Upper", "com.example.Lower",
                            "com.example.ArrayElement", "com.example.Owner", "com.example.Owner$Inner",
                            "com.example.OwnerArgument", "com.example.InnerArgument", "com.example.MethodBound"),
                     dependencies);
    }

    @Test
    public void testArrayTypesAreFollowedToTheirElementClass() throws Exception {
        compileJava(Map.of("com/example/Root.java", "package com.example; public class Root { Element[][] field; }",
                           "com/example/Element.java", "package com.example; public class Element {}",
                           "com/example/Referenced.java", "package com.example; public class Referenced {}"));

        Set<String> dependencies = collector().collect(
                List.of(load("com.example.Root"), load("[[Lcom.example.Referenced;")), List.of());

        assertEquals(Set.of("com.example.Root", "com.example.Element", "com.example.Referenced"), dependencies);
    }

    @Test
    public void testDependenciesAreFollowedTransitivelyThroughCycles() throws Exception {
        compileJava(Map.of("com/example/Root.java", "package com.example; public class Root { A a; }",
                           "com/example/A.java", "package com.example; public class A { B b; }",
                           "com/example/B.java", "package com.example; public class B { A a; C c; }",
                           "com/example/C.java", "package com.example; public class C { Root root; }"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of());

        assertEquals(Set.of("com.example.Root", "com.example.A", "com.example.B", "com.example.C"), dependencies);
    }

    @Test
    public void testClassesInOtherDirectoriesAreNotFollowed() throws Exception {
        Path otherClasses = Files.createDirectories(tempDirectory.resolve("other-classes"));
        compileJava(Map.of("com/example/Inside.java", "package com.example; public class Inside {}"));
        compileJava(otherClasses, List.of(classes),
                    Map.of("com/example/Outside.java", "package com.example; public class Outside { Inside inside; }"));
        classLoader = new URLClassLoader(new URL[]{classes.toUri().toURL(), otherClasses.toUri().toURL()});

        Set<String> dependencies = collector().collect(List.of(load("com.example.Outside")), List.of());

        assertEquals(Set.of(), dependencies);
    }

    @Test
    public void testResultsAreConsistentAcrossCallsOnTheSameCollector() throws Exception {
        compileJava(Map.of("com/example/Root.java", "package com.example; public class Root { A a; }",
                           "com/example/A.java", "package com.example; public class A {}",
                           "com/example/Other.java", "package com.example; public class Other { A a; }"));
        ClassDependencyCollector collector = collector();

        assertEquals(Set.of("com.example.Root", "com.example.A"),
                     collector.collect(List.of(load("com.example.Root")), List.of()));
        assertEquals(Set.of("com.example.Other", "com.example.A"),
                     collector.collect(List.of(load("com.example.Other")), List.of()));
        assertEquals(Set.of("com.example.Root", "com.example.A"),
                     collector.collect(List.of(load("com.example.Root")), List.of()));
    }

    @Test
    public void testAnyClassIsRecordedWhenADependencyCannotBeLoaded() throws Exception {
        compileJava(Map.of("com/example/Root.java", "package com.example; public class Root { Missing missing; }",
                           "com/example/Missing.java", "package com.example; public class Missing {}"));
        Files.delete(classes.resolve("com/example/Missing.class"));

        Set<String> dependencies = collector().collect(List.of(load("com.example.Root")), List.of("com.example.Foo"));

        assertEquals(Set.of(ClassDependencyCollector.ANY_CLASS), dependencies);
        assertTrue(logger.messages()
                         .contains("Unable to determine the class dependencies, assuming any class change affects " +
                                   "the file"));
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
