package io.github.sheikah45.fx2j.gradle.plugin;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.BuildTask;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class Fx2jPluginTest {

    @TempDir
    private Path projectPath;
    private Path buildGradlePath;

    @BeforeEach
    public void setup() throws IOException {
        buildGradlePath = projectPath.resolve("build.gradle");
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                                id 'org.openjfx.javafxplugin' version '0.1.0'
                                            }
                                           """, StandardOpenOption.CREATE_NEW);
    }

    @Test
    public void testPluginNoSource() {
        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.NO_SOURCE, compileFxml.getOutcome());
    }

    private void copyResourcesToProject(String sourceSet, String... resources) throws IOException {
        for (String resource : resources) {
            InputStream inputStream = Objects.requireNonNull(Fx2jPluginTest.class.getResourceAsStream(resource));
            Path projectResourcePath = projectPath.resolve("src")
                                                  .resolve(sourceSet)
                                                  .resolve("resources")
                                                  .resolve(resource.substring(1));
            Files.createDirectories(projectResourcePath.getParent());
            Files.copy(inputStream, projectResourcePath);
        }
    }

    @Test
    public void testPluginStrict() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                strict = true
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/bad.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .buildAndFail();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.FAILED, compileFxml.getOutcome());
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/BadBuilder.java")));
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testPluginBuilderNameCollision() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                strict = true
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/file-1.fxml", "/fxml/file_1.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .buildAndFail();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.FAILED, compileFxml.getOutcome());
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/File1Builder.java")));
    }

    @Test
    public void testPluginSource() throws IOException {
        copyResourcesToProject("main", "/fxml/integer.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.SUCCESS, compileFxml.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testPluginLoadsFromBuildCache() throws IOException {
        Files.writeString(projectPath.resolve("settings.gradle"), """
                                                                  buildCache {
                                                                      local {
                                                                          directory = new File(rootDir, 'build-cache')
                                                                      }
                                                                  }
                                                                  """);

        copyResourcesToProject("main", "/fxml/integer.fxml");

        GradleRunner runner = GradleRunner.create()
                                          .withProjectDir(projectPath.toFile())
                                          .withArguments("compileFx2j", "--build-cache")
                                          .withPluginClasspath()
                                          .forwardOutput();

        BuildTask firstCompile = runner.build().task(":compileFx2j");
        assertNotNull(firstCompile);
        assertEquals(TaskOutcome.SUCCESS, firstCompile.getOutcome());

        Path generatedSources = projectPath.resolve("src/fx2j");
        try (Stream<Path> files = Files.walk(generatedSources)) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }

        BuildTask secondCompile = runner.build().task(":compileFx2j");
        assertNotNull(secondCompile);
        assertEquals(TaskOutcome.FROM_CACHE, secondCompile.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testExcludes() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                excludes.add("fxml/double.fxml")
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.SUCCESS, compileFxml.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testIncludes() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                includes.add("fxml/integer.fxml")
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.SUCCESS, compileFxml.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testSourceSet() throws IOException {
        Files.writeString(buildGradlePath, """
                                            sourceSets {
                                                other
                                            }
                                           
                                            fx2j {
                                                baseSourceSetName = "other"
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/double.fxml");
        copyResourcesToProject("other", "/fxml/integer.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.SUCCESS, compileFxml.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testBasePackage() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                basePackage = "fx2j.extended.builder"
                                            }
                                           """, StandardOpenOption.APPEND);

        copyResourcesToProject("main", "/fxml/integer.fxml");

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("compileFx2j")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask compileFxml = result.task(":compileFx2j");
        assertNotNull(compileFxml);
        assertEquals(TaskOutcome.SUCCESS, compileFxml.getOutcome());
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/extended/builder/fxml/IntegerBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/extended/builder/Fx2jBuilderFinder.java")));
    }

    @Test
    public void testFx2jJarOnRuntimeClasspathWithoutRealizingTheJarTask() throws IOException {
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                            }

                                            tasks.register("printRuntimeClasspath") {
                                                def runtimeClasspath = configurations.runtimeClasspath
                                                dependsOn runtimeClasspath
                                                doLast {
                                                    runtimeClasspath.files.each { println "RUNTIME_ENTRY " + it.name }
                                                }
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("printRuntimeClasspath")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask fx2jJar = result.task(":fx2jJar");
        assertNotNull(fx2jJar);
        assertEquals(TaskOutcome.SUCCESS, fx2jJar.getOutcome());
        assertTrue(result.getOutput().contains("RUNTIME_ENTRY " + projectPath.getFileName() + "-fx2j.jar"));
    }

    @Test
    public void testTasksRealizedAfterTheRuntimeClasspathIsResolved() throws IOException {
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                            }

                                            afterEvaluate {
                                                configurations.runtimeClasspath.resolve()
                                                tasks.names.each { tasks.findByName(it) }
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("help")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask help = result.task(":help");
        assertNotNull(help);
        assertEquals(TaskOutcome.SUCCESS, help.getOutcome());
    }

    @Test
    public void testFx2jJarAddedToTheConfiguredBaseSourceSet() throws IOException {
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                            }

                                            sourceSets {
                                                other
                                            }

                                            fx2j {
                                                baseSourceSetName = "other"
                                            }

                                            tasks.register("printRuntimeOnly") {
                                                dependsOn tasks.named("fx2jJar")
                                                def mainRuntimeOnly = configurations.runtimeOnly
                                                def otherRuntimeOnly = configurations.otherRuntimeOnly
                                                doLast {
                                                    println "MAIN_RUNTIME_ONLY " + mainRuntimeOnly.dependencies.size()
                                                    println "OTHER_RUNTIME_ONLY " + otherRuntimeOnly.dependencies.size()
                                                }
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("printRuntimeOnly")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        assertTrue(result.getOutput().contains("MAIN_RUNTIME_ONLY 0"));
        assertTrue(result.getOutput().contains("OTHER_RUNTIME_ONLY 1"));
    }

    @Test
    public void testPluginWithoutTheJavaPluginRegistersNothing() throws IOException {
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'io.github.sheikah45.fx2j'
                                            }

                                            tasks.register("probe") {
                                                def hasFx2jJar = tasks.names.contains("fx2jJar")
                                                def hasCompileFx2j = tasks.names.contains("compileFx2j")
                                                doLast {
                                                    println "HAS_FX2J_JAR " + hasFx2jJar
                                                    println "HAS_COMPILE_FX2J " + hasCompileFx2j
                                                }
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("probe")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask probe = result.task(":probe");
        assertNotNull(probe);
        assertEquals(TaskOutcome.SUCCESS, probe.getOutcome());
        assertTrue(result.getOutput().contains("HAS_FX2J_JAR false"));
        assertTrue(result.getOutput().contains("HAS_COMPILE_FX2J false"));
    }

    @Test
    public void testPluginAppliedBeforeTheJavaPlugin() throws IOException {
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'io.github.sheikah45.fx2j'
                                                id 'java'
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);

        BuildResult result = GradleRunner.create()
                                         .withProjectDir(projectPath.toFile())
                                         .withArguments("fx2jJar")
                                         .withPluginClasspath()
                                         .forwardOutput()
                                         .build();

        BuildTask fx2jJar = result.task(":fx2jJar");
        assertNotNull(fx2jJar);
        assertEquals(TaskOutcome.SUCCESS, fx2jJar.getOutcome());
    }

    @Test
    public void testIncrementalOnlyRecompilesChangedFiles() throws IOException {
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");
        Path integerBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java");
        Path doubleBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        FileTime doubleBuilderModified = Files.getLastModifiedTime(doubleBuilder);
        assertFalse(Files.readString(integerBuilder).contains("int0 = 1;"));

        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"0\"", "fx:value=\"1\"");

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertTrue(Files.readString(integerBuilder).contains("int0 = 1;"));
        assertEquals(doubleBuilderModified, Files.getLastModifiedTime(doubleBuilder));
        assertFinderReferences("fxml.IntegerBuilder", "fxml.DoubleBuilder");
    }

    private BuildTask compileFx2j() {
        return Objects.requireNonNull(compileFx2jRunner().build().task(":compileFx2j"));
    }

    private void replaceInProjectResource(String sourceSet, String resource, String target, String replacement)
            throws IOException {
        Path resourcePath = projectPath.resolve("src").resolve(sourceSet).resolve("resources").resolve(resource);
        String content = Files.readString(resourcePath);
        assertTrue(content.contains(target));
        Files.writeString(resourcePath, content.replace(target, replacement));
    }

    @Test
    public void testCompatibleWithTheConfigurationCache() throws IOException {
        // Only the plugins under test, so a configuration cache problem can only come from the fx2j plugin
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                            }
                                           """, StandardOpenOption.TRUNCATE_EXISTING);
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");
        GradleRunner runner = GradleRunner.create()
                                          .withProjectDir(projectPath.toFile())
                                          .withPluginClasspath()
                                          .forwardOutput();

        BuildResult firstResult = runner.withArguments("compileFx2j", "--configuration-cache").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(firstResult.task(":compileFx2j")).getOutcome());
        assertTrue(firstResult.getOutput().contains("Configuration cache entry stored."));

        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"0\"", "fx:value=\"1\"");

        BuildResult secondResult = runner.withArguments("compileFx2j", "--configuration-cache", "--info").build();
        assertTrue(secondResult.getOutput().contains("Configuration cache entry reused."));
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(secondResult.task(":compileFx2j")).getOutcome());
        assertTrue(secondResult.getOutput().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertTrue(Files.readString(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java"))
                        .contains("int0 = 1;"));
    }

    @Test
    public void testBuildCompatibleWithTheConfigurationCache() throws IOException {
        // Only the plugins under test, so a configuration cache problem can only come from the fx2j plugin
        Files.writeString(buildGradlePath, """
                                            plugins {
                                                id 'java'
                                                id 'io.github.sheikah45.fx2j'
                                            }
                                           
                                            dependencies {
                                                implementation files('%s')
                                            }
                                           """.formatted(fx2jApiLocation()), StandardOpenOption.TRUNCATE_EXISTING);
        copyResourcesToProject("main", "/fxml/integer.fxml");
        GradleRunner runner = GradleRunner.create()
                                          .withProjectDir(projectPath.toFile())
                                          .withArguments("build", "--configuration-cache",
                                                         "-Dorg.gradle.configuration-cache.problems=fail")
                                          .withPluginClasspath()
                                          .forwardOutput();

        BuildResult firstResult = runner.build();
        assertTrue(firstResult.getOutput().contains("Configuration cache entry stored."));
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(firstResult.task(":compileFx2j")).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(firstResult.task(":fx2jJar")).getOutcome());
        assertTrue(Files.exists(projectPath.resolve("build/libs").resolve(projectPath.getFileName() + "-fx2j.jar")));

        BuildResult secondResult = runner.build();
        assertTrue(secondResult.getOutput().contains("Configuration cache entry reused."));
        assertEquals(TaskOutcome.UP_TO_DATE, Objects.requireNonNull(secondResult.task(":compileFx2j")).getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, Objects.requireNonNull(secondResult.task(":fx2jJar")).getOutcome());
    }

    /**
     * The fx2j api classes the generated builders compile against, taken from the test runtime classpath so the test
     * projects do not need to resolve them from a repository.
     */
    private static String fx2jApiLocation() {
        try {
            Class<?> apiClass = Class.forName("io.github.sheikah45.fx2j.api.Fx2jBuilder");
            URL location = apiClass.getProtectionDomain().getCodeSource().getLocation();
            return Path.of(location.toURI()).toString().replace(File.separatorChar, '/');
        } catch (ClassNotFoundException | URISyntaxException exception) {
            throw new IllegalStateException("fx2j api is not on the test runtime classpath", exception);
        }
    }

    @Test
    public void testCompatibleWithIsolatedProjects() throws IOException {
        // The fx2j plugin is applied to two sibling projects so any cross project access fails the build
        Files.writeString(projectPath.resolve("settings.gradle"), """
                                                                  rootProject.name = 'isolated'
                                                                  include 'first', 'second'
                                                                  """);
        Files.writeString(buildGradlePath, "", StandardOpenOption.TRUNCATE_EXISTING);
        for (String subproject : List.of("first", "second")) {
            writeProjectFile(subproject + "/build.gradle", """
                                                           plugins {
                                                               id 'java'
                                                               id 'io.github.sheikah45.fx2j'
                                                           }
                                                           
                                                           dependencies {
                                                               implementation files('%s')
                                                           }
                                                           """.formatted(fx2jApiLocation()));
            Path fxmlPath = projectPath.resolve(subproject).resolve("src/main/resources/fxml/integer.fxml");
            Files.createDirectories(fxmlPath.getParent());
            try (InputStream inputStream = Objects.requireNonNull(
                    Fx2jPluginTest.class.getResourceAsStream("/fxml/integer.fxml"))) {
                Files.copy(inputStream, fxmlPath);
            }
        }

        GradleRunner runner = GradleRunner.create()
                                          .withProjectDir(projectPath.toFile())
                                          .withArguments("build", "-Dorg.gradle.unsafe.isolated-projects=true")
                                          .withPluginClasspath()
                                          .forwardOutput();

        BuildResult firstResult = runner.build();
        assertTrue(firstResult.getOutput().contains("Configuration cache entry stored."));
        for (String subproject : List.of("first", "second")) {
            assertEquals(TaskOutcome.SUCCESS,
                         Objects.requireNonNull(firstResult.task(":" + subproject + ":compileFx2j")).getOutcome());
            assertEquals(TaskOutcome.SUCCESS,
                         Objects.requireNonNull(firstResult.task(":" + subproject + ":fx2jJar")).getOutcome());
            assertTrue(Files.exists(projectPath.resolve(subproject)
                                               .resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        }

        BuildResult secondResult = runner.build();
        assertTrue(secondResult.getOutput().contains("Configuration cache entry reused."));
        for (String subproject : List.of("first", "second")) {
            assertEquals(TaskOutcome.UP_TO_DATE,
                         Objects.requireNonNull(secondResult.task(":" + subproject + ":compileFx2j")).getOutcome());
        }
    }

    private GradleRunner compileFx2jRunner(String... extraArguments) {
        List<String> arguments = new ArrayList<>(List.of("compileFx2j"));
        arguments.addAll(List.of(extraArguments));
        return GradleRunner.create()
                           .withProjectDir(projectPath.toFile())
                           .withArguments(arguments)
                           .withPluginClasspath()
                           .forwardOutput();
    }

    private void assertFinderReferences(String... builderClasses) throws IOException {
        String finder = Files.readString(projectPath.resolve("src/fx2j/java/fx2j/builder/Fx2jBuilderFinder.java"));
        for (String builderClass : builderClasses) {
            assertTrue(finder.contains(builderClass), () -> "Finder does not reference " + builderClass);
        }
    }

    @Test
    public void testFixedFailureIsCompiledIncrementally() throws IOException {
        useStrictNonModular();
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");
        Path doubleBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        FileTime doubleBuilderModified = Files.getLastModifiedTime(doubleBuilder);

        copyResourcesToProject("main", "/fxml/bad.fxml");
        BuildResult failedResult = compileFx2jRunner().buildAndFail();
        assertEquals(TaskOutcome.FAILED, Objects.requireNonNull(failedResult.task(":compileFx2j")).getOutcome());

        replaceInProjectResource("main", "fxml/bad.fxml", "fx:value=\"a\"", "fx:value=\"2\"");

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling 1 out of 3 fxml files incrementally"));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/BadBuilder.java")));
        assertEquals(doubleBuilderModified, Files.getLastModifiedTime(doubleBuilder));
        assertFinderReferences("fxml.IntegerBuilder", "fxml.DoubleBuilder", "fxml.BadBuilder");
    }

    @Test
    public void testClassApiChangeOnlyRecompilesDependentFiles() throws IOException {
        writeFooAndBarProject("public class Foo {}");
        Path barBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/BarBuilder.java");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        FileTime barBuilderModified = Files.getLastModifiedTime(barBuilder);

        writeProjectFile("src/main/java/com/example/Foo.java", """
                                                               package com.example;
                                                               public class Foo {
                                                                   public void added() {}
                                                               }
                                                               """);

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling 1 out of 2 fxml files incrementally"));
        assertEquals(barBuilderModified, Files.getLastModifiedTime(barBuilder));
        assertFinderReferences("fxml.FooBuilder", "fxml.BarBuilder");
    }

    @Test
    public void testForceFullCompileRecompilesAllFiles() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                forceFullCompile = true
                                            }
                                           """, StandardOpenOption.APPEND);
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"0\"", "fx:value=\"1\"");

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("A full compilation is forced, compiling all fxml files"));
        assertTrue(result.getOutput().contains("Compiling all 2 fxml files"));
        assertTrue(Files.readString(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java"))
                        .contains("int0 = 1;"));
    }

    @Test
    public void testForcingFullCompileDoesNotRerunTheTask() throws IOException {
        copyResourcesToProject("main", "/fxml/integer.fxml");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                forceFullCompile = true
                                            }
                                           """, StandardOpenOption.APPEND);

        assertEquals(TaskOutcome.UP_TO_DATE, compileFx2j().getOutcome());
    }

    @Test
    public void testRerunRecompilesAllFiles() throws IOException {
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());

        BuildResult result = compileFx2jRunner("--rerun", "--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling all 2 fxml files"));
        assertFinderReferences("fxml.IntegerBuilder", "fxml.DoubleBuilder");
    }

    private void writeFooAndBarProject(String fooClassBody) throws IOException {
        writeProjectFile("src/main/java/com/example/Foo.java", "package com.example;\n" + fooClassBody);
        writeProjectFile("src/main/java/com/example/Bar.java", "package com.example; public class Bar {}");
        writeProjectFile("src/main/resources/fxml/foo.fxml", """
                                                             <?import com.example.Foo?>
                                                             <Foo xmlns:fx="http://javafx.com/fxml"/>
                                                             """);
        writeProjectFile("src/main/resources/fxml/bar.fxml", """
                                                             <?import com.example.Bar?>
                                                             <Bar xmlns:fx="http://javafx.com/fxml"/>
                                                             """);
    }

    private void writeProjectFile(String relativePath, String content) throws IOException {
        Path path = projectPath.resolve(relativePath);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    @Test
    public void testClassImplementationChangeDoesNotRecompile() throws IOException {
        writeFooAndBarProject("public class Foo { public int value() { return 1; } }");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        writeProjectFile("src/main/java/com/example/Foo.java",
                         "package com.example; public class Foo { public int value() { return 2; } }");

        assertEquals(TaskOutcome.UP_TO_DATE, compileFx2j().getOutcome());
    }

    @Test
    public void testClasspathEntriesChangeRecompilesAllFiles() throws IOException {
        writeFooAndBarProject("public class Foo {}");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        writeProjectFile("extra/com/example/Extra.class", "not a real class");
        Files.writeString(buildGradlePath, """
                                            dependencies {
                                                implementation files('extra')
                                            }
                                           """, StandardOpenOption.APPEND);

        BuildResult result = compileFx2jRunner("--info").build();
        assertTrue(result.getOutput().contains("The classpath entries changed, compiling all fxml files"));
        assertTrue(result.getOutput().contains("Compiling all 2 fxml files"));
    }

    private void useStrictNonModular() throws IOException {
        // Without named modules on the classpath the modular class loader fails, which strict mode reports as an error
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                strict = true
                                                modularizeIfPossible = false
                                            }
                                           """, StandardOpenOption.APPEND);
    }

    @Test
    public void testFailedExecutionLeavesOutputsUntouched() throws IOException {
        useStrictNonModular();
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");
        Path integerBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java");
        Path doubleBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/DoubleBuilder.java");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        FileTime integerBuilderModified = Files.getLastModifiedTime(integerBuilder);
        FileTime doubleBuilderModified = Files.getLastModifiedTime(doubleBuilder);

        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"0\"", "fx:value=\"a\"");
        BuildResult failedResult = compileFx2jRunner().buildAndFail();
        assertEquals(TaskOutcome.FAILED, Objects.requireNonNull(failedResult.task(":compileFx2j")).getOutcome());
        assertEquals(integerBuilderModified, Files.getLastModifiedTime(integerBuilder));
        assertEquals(doubleBuilderModified, Files.getLastModifiedTime(doubleBuilder));

        // Gradle discards a failed execution that left the outputs unchanged, so restoring the last successful
        // content makes the task up-to-date again
        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"a\"", "fx:value=\"0\"");
        assertEquals(TaskOutcome.UP_TO_DATE, compileFx2j().getOutcome());
    }

    private void useJavaFxControls() throws IOException {
        Files.writeString(buildGradlePath, """
                                            repositories {
                                                mavenCentral()
                                            }
                                           
                                            javafx {
                                                version = "21"
                                                modules = ["javafx.controls"]
                                            }
                                           """, StandardOpenOption.APPEND);
    }

    @Test
    public void testChangedExcludedIncludeRecompilesIncludingFile() throws IOException {
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                excludes.add("fxml/include/child.fxml")
                                            }
                                           """, StandardOpenOption.APPEND);
        useJavaFxControls();

        copyResourcesToProject("main", "/fxml/include/parent.fxml", "/fxml/include/child.fxml");
        Path parentBuilder = projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/include/ParentBuilder.java");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/include/ChildBuilder.java")));
        assertTrue(Files.readString(parentBuilder).contains("Label label0 ="));

        replaceInProjectResource("main", "fxml/include/child.fxml", "Label", "Button");

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling 1 out of 1 fxml files incrementally"));
        assertTrue(Files.readString(parentBuilder).contains("Button button0 ="));
    }

    @Test
    public void testSettingsChangeRecompilesAllFiles() throws IOException {
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        assertEquals(TaskOutcome.SUCCESS, compileFx2j().getOutcome());
        Files.writeString(buildGradlePath, """
                                            fx2j {
                                                basePackage = "fx2j.extended.builder"
                                            }
                                           """, StandardOpenOption.APPEND);

        BuildResult result = compileFx2jRunner("--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling all 2 fxml files"));
        assertFalse(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java")));
        assertTrue(Files.exists(projectPath.resolve("src/fx2j/java/fx2j/extended/builder/fxml/IntegerBuilder.java")));
    }

    @Test
    public void testFullCompilationAfterLoadingFromBuildCache() throws IOException {
        Files.writeString(projectPath.resolve("settings.gradle"), """
                                                                  buildCache {
                                                                      local {
                                                                          directory = new File(rootDir, 'build-cache')
                                                                      }
                                                                  }
                                                                  """);
        copyResourcesToProject("main", "/fxml/integer.fxml", "/fxml/double.fxml");

        assertEquals(TaskOutcome.SUCCESS,
                     Objects.requireNonNull(compileFx2jRunner("--build-cache").build().task(":compileFx2j"))
                            .getOutcome());
        try (Stream<Path> files = Files.walk(projectPath.resolve("src/fx2j"))) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }
        assertEquals(TaskOutcome.FROM_CACHE,
                     Objects.requireNonNull(compileFx2jRunner("--build-cache").build().task(":compileFx2j"))
                            .getOutcome());

        replaceInProjectResource("main", "fxml/integer.fxml", "fx:value=\"0\"", "fx:value=\"1\"");

        BuildResult result = compileFx2jRunner("--build-cache", "--info").build();
        assertEquals(TaskOutcome.SUCCESS, Objects.requireNonNull(result.task(":compileFx2j")).getOutcome());
        assertTrue(result.getOutput().contains("Compiling all 2 fxml files"));
        assertTrue(Files.readString(projectPath.resolve("src/fx2j/java/fx2j/builder/fxml/IntegerBuilder.java"))
                        .contains("int0 = 1;"));
        assertFinderReferences("fxml.IntegerBuilder", "fxml.DoubleBuilder");
    }

    @AfterEach
    public void teardown() throws IOException {
        try (Stream<Path> files = Files.walk(projectPath)) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }
    }

}
