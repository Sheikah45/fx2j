package io.github.sheikah45.fx2j.maven.plugin;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs real Maven builds against the fx2j artifacts the Gradle build publishes into a test repository.
 */
@Execution(ExecutionMode.CONCURRENT)
public class Fx2jMavenPluginTest {

    private static final Path MAVEN_HOME = Path.of(System.getProperty("fx2j.maven.home"));
    private static final Path REPOSITORY = Path.of(System.getProperty("fx2j.test.repository"));
    private static final String VERSION = System.getProperty("fx2j.version");
    private static final Path USER_REPOSITORY = Path.of(System.getProperty("user.home"), ".m2", "repository");

    @TempDir
    private Path projectPath;

    private Path fooBuilderClass;
    private Path barBuilderClass;

    /**
     * Runs a single build through the whole lifecycle before the concurrent tests start, so every plugin and
     * dependency is downloaded exactly once. The tests themselves then run Maven offline.
     */
    @BeforeAll
    public static void downloadDependencies(@TempDir Path warmupPath) throws Exception {
        writeProject(warmupPath);
        // The install plugin is still resolved when skipped, without installing anything into the repository
        maven(warmupPath, false, "install", "-Dmaven.install.skip=true").assertSuccess();
    }

    private static void writeProject(Path directory) throws IOException {
        writePom(directory, "");
        writeFile(directory, "src/main/java/com/example/Foo.java", "package com.example; public class Foo {}");
        writeFile(directory, "src/main/java/com/example/Bar.java", "package com.example; public class Bar {}");
        writeFile(directory, "src/main/resources/fxml/foo.fxml", """
                                                                 <?import com.example.Foo?>
                                                                 <Foo xmlns:fx="http://javafx.com/fxml"/>
                                                                 """);
        writeFile(directory, "src/main/resources/fxml/bar.fxml", """
                                                                 <?import com.example.Bar?>
                                                                 <Bar xmlns:fx="http://javafx.com/fxml"/>
                                                                 """);
    }

    private static MavenResult maven(Path directory, boolean offline, String... arguments) throws Exception {
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        Path executable = MAVEN_HOME.resolve("bin").resolve(windows ? "mvn.cmd" : "mvn");
        List<String> command = new ArrayList<>(List.of(executable.toString(), "--batch-mode", "--errors",
                                                       "-Dmaven.repo.local=" + REPOSITORY,
                                                       "-Dmaven.repo.local.tail=" + USER_REPOSITORY));
        if (offline) {
            command.add("--offline");
        }
        command.addAll(List.of(arguments));
        ProcessResult result = run(directory, command);
        return new MavenResult(result.exitCode(), result.output());
    }

    private static void writePom(Path directory, String pluginConfiguration) throws IOException {
        writeFile(directory, "pom.xml", """
                             <project xmlns="http://maven.apache.org/POM/4.0.0">
                                 <modelVersion>4.0.0</modelVersion>
                                 <groupId>com.example</groupId>
                                 <artifactId>app</artifactId>
                                 <version>1.0</version>
                             
                                 <properties>
                                     <maven.compiler.release>21</maven.compiler.release>
                                     <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                                 </properties>
                             
                                 <dependencies>
                                     <dependency>
                                         <groupId>io.github.sheikah45.fx2j</groupId>
                                         <artifactId>fx2j-api</artifactId>
                                         <version>%1$s</version>
                                     </dependency>
                                 </dependencies>
                             
                                 <build>
                                     <plugins>
                                         <plugin>
                                             <groupId>io.github.sheikah45.fx2j</groupId>
                                             <artifactId>fx2j-maven-plugin</artifactId>
                                             <version>%1$s</version>
                                             <executions>
                                                 <execution>
                                                     <goals>
                                                         <goal>compile</goal>
                                                         <goal>jar</goal>
                                                     </goals>
                                                 </execution>
                                             </executions>
                                             <configuration>%2$s</configuration>
                                         </plugin>
                                     </plugins>
                                 </build>
                             </project>
                             """.formatted(VERSION, pluginConfiguration));
    }

    private static void writeFile(Path directory, String relativePath, String content) throws IOException {
        Path path = directory.resolve(relativePath);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private static ProcessResult run(Path directory, List<String> command) throws Exception {
        ProcessBuilder processBuilder = new ProcessBuilder(command).directory(directory.toFile())
                                                                   .redirectErrorStream(true);
        processBuilder.environment().put("JAVA_HOME", System.getProperty("java.home"));
        Process process = processBuilder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            throw new IllegalStateException("Timed out running " + command);
        }
        return new ProcessResult(process.exitValue(), output);
    }

    @BeforeEach
    public void setup() throws IOException {
        writeProject(projectPath);
        fooBuilderClass = projectPath.resolve("target/fx2j-classes/fx2j/builder/fxml/FooBuilder.class");
        barBuilderClass = projectPath.resolve("target/fx2j-classes/fx2j/builder/fxml/BarBuilder.class");
    }

    @Test
    public void testGeneratesAndCompilesBuilders() throws Exception {
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling all 2 fxml files"));
        assertTrue(
                Files.exists(projectPath.resolve("target/generated-sources/fx2j/fx2j/builder/fxml/FooBuilder.java")));
        assertTrue(Files.exists(fooBuilderClass));
        assertTrue(Files.exists(barBuilderClass));
        assertTrue(Files.exists(projectPath.resolve("target/fx2j-classes/fx2j/builder/Fx2jBuilderFinder.class")));
        assertEquals("fx2j.builder.Fx2jBuilderFinder", Files.readString(projectPath.resolve(
                "target/fx2j-classes/META-INF/services/io.github.sheikah45.fx2j.api.Fx2jBuilderFinder")));
        // Nothing is added to the project's own classes, and without a project module there is no builder module
        assertFalse(Files.exists(projectPath.resolve("target/classes/fx2j")));
        assertFalse(Files.exists(projectPath.resolve("target/fx2j-classes/module-info.class")));
    }

    private void writePom(String pluginConfiguration) throws IOException {
        writePom(projectPath, pluginConfiguration);
    }

    private void writeFile(String relativePath, String content) throws IOException {
        writeFile(projectPath, relativePath, content);
    }

    private MavenResult maven(String... arguments) throws Exception {
        // Everything was downloaded by the warmup build, so the tests never download anything themselves
        return maven(projectPath, true, arguments);
    }

    private ProcessResult run(List<String> command) throws Exception {
        return run(projectPath, command);
    }

    @Test
    public void testPackagesAndAttachesBuilderJar() throws Exception {
        MavenResult result = maven("install");

        result.assertSuccess();
        Path builderJar = projectPath.resolve("target/app-1.0-fx2j.jar");
        assertTrue(Files.exists(builderJar));
        try (JarFile jarFile = new JarFile(builderJar.toFile())) {
            assertNotNull(jarFile.getEntry("fx2j/builder/fxml/FooBuilder.class"));
            assertNotNull(jarFile.getEntry("META-INF/services/io.github.sheikah45.fx2j.api.Fx2jBuilderFinder"));
            assertEquals("fx2j.builder", jarFile.getManifest().getMainAttributes().getValue("Automatic-Module-Name"));
        }
        // Attached with the classifier, so it is installed next to the project's jar
        assertTrue(Files.exists(REPOSITORY.resolve("com/example/app/1.0/app-1.0-fx2j.jar")));
    }

    @Test
    public void testBuildersAreFoundAtRuntime() throws Exception {
        writeFile("src/main/java/com/example/Main.java", """
                                                         package com.example;
                                                         
                                                         import io.github.sheikah45.fx2j.api.Fx2jBuilder;
                                                         import io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
                                                         import java.util.ServiceLoader;
                                                         
                                                         public class Main {
                                                             public static void main(String[] args) {
                                                                 for (Fx2jBuilderFinder finder : ServiceLoader.load(Fx2jBuilderFinder.class)) {
                                                                     Fx2jBuilder<?, ?> builder = finder.findBuilder(Main.class.getResource("/fxml/foo.fxml"));
                                                                     builder.build(null, null, null, null);
                                                                     System.out.println("ROOT " + builder.getRoot().getClass().getName());
                                                                 }
                                                             }
                                                         }
                                                         """);
        maven("package").assertSuccess();

        ProcessResult result = run(List.of(java(), "-cp", runtimePath(), "com.example.Main"));

        assertEquals(0, result.exitCode(), result.output());
        assertTrue(result.output().contains("ROOT com.example.Foo"), result.output());
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private String runtimePath() {
        Path apiJar = REPOSITORY.resolve("io/github/sheikah45/fx2j/fx2j-api/%1$s/fx2j-api-%1$s.jar".formatted(VERSION));
        return String.join(File.pathSeparator, projectPath.resolve("target/classes").toString(),
                           projectPath.resolve("target/app-1.0-fx2j.jar").toString(), apiJar.toString());
    }

    @Test
    public void testUnchangedBuildIsUpToDate() throws Exception {
        maven("process-classes").assertSuccess();
        FileTime fooBuilderModified = Files.getLastModifiedTime(fooBuilderClass);

        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("The fx2j builders are up to date"));
        assertEquals(fooBuilderModified, Files.getLastModifiedTime(fooBuilderClass));
    }

    @Test
    public void testFxmlChangeOnlyRecompilesThatFile() throws Exception {
        maven("process-classes").assertSuccess();
        FileTime barBuilderModified = Files.getLastModifiedTime(barBuilderClass);

        writeFile("src/main/resources/fxml/foo.fxml", """
                                                      <?import com.example.Foo?>
                                                      <!-- changed -->
                                                      <Foo xmlns:fx="http://javafx.com/fxml"/>
                                                      """);
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertEquals(barBuilderModified, Files.getLastModifiedTime(barBuilderClass));
    }

    @Test
    public void testClassChangeOnlyRecompilesDependentFiles() throws Exception {
        maven("process-classes").assertSuccess();
        FileTime fooBuilderModified = Files.getLastModifiedTime(fooBuilderClass);
        FileTime barBuilderModified = Files.getLastModifiedTime(barBuilderClass);

        // Maven recompiles every class of the module, but Bar.class keeps the same content
        writeFile("src/main/java/com/example/Foo.java",
                  "package com.example; public class Foo { public void added() {} }");
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertNotEquals(fooBuilderModified, Files.getLastModifiedTime(fooBuilderClass));
        assertEquals(barBuilderModified, Files.getLastModifiedTime(barBuilderClass));
    }

    @Test
    public void testRemovedFxmlRemovesItsBuilder() throws Exception {
        maven("process-classes").assertSuccess();

        Files.delete(projectPath.resolve("src/main/resources/fxml/bar.fxml"));
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling 0 out of 1 fxml files incrementally"));
        assertFalse(Files.exists(barBuilderClass));
        assertTrue(Files.exists(fooBuilderClass));
        assertFalse(Files.readString(
                                 projectPath.resolve("target/generated-sources/fx2j/fx2j/builder/Fx2jBuilderFinder.java"))
                         .contains("BarBuilder"));
    }

    @Test
    public void testMissingClassesAreRecompiled() throws Exception {
        maven("process-classes").assertSuccess();

        Files.delete(fooBuilderClass);
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling all 2 fxml files"));
        assertTrue(Files.exists(fooBuilderClass));
    }

    @Test
    public void testForceFullCompile() throws Exception {
        maven("process-classes").assertSuccess();

        MavenResult result = maven("process-classes", "-Dfx2j.forceFullCompile=true");

        result.assertSuccess();
        assertTrue(result.output().contains("A full compilation is forced, compiling all fxml files"));
        assertTrue(result.output().contains("Compiling all 2 fxml files"));
    }

    @Test
    public void testStrictFailureFailsTheBuild() throws Exception {
        writePom("<strict>true</strict>");
        writeFile("src/main/resources/fxml/bad.fxml", """
                                                      <?import com.example.Missing?>
                                                      <Missing xmlns:fx="http://javafx.com/fxml"/>
                                                      """);

        MavenResult result = maven("process-classes");

        assertNotEquals(0, result.exitCode());
        assertTrue(result.output().contains("Some files failed to be compiled and the strict option is selected"));
    }

    @Test
    public void testModularProjectGetsBuilderModule() throws Exception {
        writeFile("src/main/java/module-info.java", """
                                                    module app {
                                                        requires io.github.sheikah45.fx2j.api;
                                                        exports com.example;
                                                        uses io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
                                                    }
                                                    """);
        writeFile("src/main/java/com/example/Main.java", """
                                                         package com.example;
                                                         
                                                         import io.github.sheikah45.fx2j.api.Fx2jBuilder;
                                                         import io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
                                                         import java.util.ServiceLoader;
                                                         
                                                         public class Main {
                                                             public static void main(String[] args) {
                                                                 for (Fx2jBuilderFinder finder : ServiceLoader.load(Fx2jBuilderFinder.class)) {
                                                                     Fx2jBuilder<?, ?> builder = finder.findBuilder(Main.class.getResource("/fxml/foo.fxml"));
                                                                     builder.build(null, null, null, null);
                                                                     System.out.println("ROOT " + builder.getRoot().getClass().getName());
                                                                 }
                                                             }
                                                         }
                                                         """);

        maven("package").assertSuccess();

        assertTrue(Files.exists(projectPath.resolve("target/fx2j-classes/module-info.class")));
        String moduleInfo = Files.readString(projectPath.resolve("target/generated-sources/fx2j/module-info.java"));
        assertTrue(moduleInfo.contains("module fx2j.builder"), moduleInfo);
        assertTrue(moduleInfo.contains("requires app;"), moduleInfo);

        // The builder module is bound as a provider of the service the application module uses
        ProcessResult result = run(List.of(java(), "--module-path", runtimePath(), "-m", "app/com.example.Main"));

        assertEquals(0, result.exitCode(), result.output());
        assertTrue(result.output().contains("ROOT com.example.Foo"), result.output());
    }

    @Test
    public void testModularProjectIsIncremental() throws Exception {
        writeFile("src/main/java/module-info.java", """
                                                    module app {
                                                        requires io.github.sheikah45.fx2j.api;
                                                        exports com.example;
                                                    }
                                                    """);
        maven("process-classes").assertSuccess();
        FileTime barBuilderModified = Files.getLastModifiedTime(barBuilderClass);

        writeFile("src/main/resources/fxml/foo.fxml", """
                                                      <?import com.example.Foo?>
                                                      <!-- changed -->
                                                      <Foo xmlns:fx="http://javafx.com/fxml"/>
                                                      """);
        MavenResult result = maven("process-classes");

        result.assertSuccess();
        assertTrue(result.output().contains("Compiling 1 out of 2 fxml files incrementally"));
        // Only the changed fxml file is processed again, but the module is recompiled as a whole
        assertNotEquals(barBuilderModified, Files.getLastModifiedTime(barBuilderClass));
    }

    private record ProcessResult(int exitCode, String output) {}

    private record MavenResult(int exitCode, String output) {
        void assertSuccess() {
            assertEquals(0, exitCode, output);
        }
    }
}
