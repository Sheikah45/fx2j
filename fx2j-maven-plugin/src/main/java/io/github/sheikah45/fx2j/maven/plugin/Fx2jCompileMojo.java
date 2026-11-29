package io.github.sheikah45.fx2j.maven.plugin;

import io.github.sheikah45.fx2j.compiler.Fx2jChanges;
import io.github.sheikah45.fx2j.compiler.Fx2jCompilationException;
import io.github.sheikah45.fx2j.compiler.Fx2jCompileRequest;
import io.github.sheikah45.fx2j.compiler.Fx2jCompileResult;
import io.github.sheikah45.fx2j.compiler.Fx2jIncrementalCompiler;
import io.github.sheikah45.fx2j.compiler.FxmlFileSelector;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Generates an fx2j builder for every fxml file and compiles the builders into their own class directory, together
 * with the ServiceProvider file that lets {@code Fx2jLoader} find them. The {@code jar} goal packages that directory
 * into a separate jar.
 * <p>
 * When the project is a named module, the builders get a module of their own that requires it and provides the
 * builder finder, so the project's module descriptor only has to export the packages the fxml files reference.
 * <p>
 * It runs after the {@code compile} phase, because generating the builders requires the compiled classes the fxml
 * files reference. The compilation is incremental: only the fxml files that changed, that include a changed file, or
 * that depend on a project class that changed are regenerated.
 */
@Mojo(name = "compile", defaultPhase = LifecyclePhase.PROCESS_CLASSES,
      requiresDependencyResolution = ResolutionScope.COMPILE, threadSafe = true)
public class Fx2jCompileMojo extends AbstractMojo {

    private static final String SERVICE_FILE = "META-INF/services/io.github.sheikah45.fx2j.api.Fx2jBuilderFinder";

    /**
     * The project the builders are generated for.
     */
    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;
    /**
     * The descriptor of this plugin. Its version is part of the configuration, so a new plugin version recompiles
     * every fxml file.
     */
    @Parameter(defaultValue = "${plugin}", readonly = true, required = true)
    private PluginDescriptor pluginDescriptor;
    /**
     * The Java release the builders are compiled for. The release of the JDK running Maven is used when it is not set.
     */
    @Parameter(property = "maven.compiler.release")
    private @Nullable String release;

    /**
     * The directory the fxml files are in. Paths relative to it determine the package and name of each builder.
     */
    @Parameter(property = "fx2j.fxmlDirectory", defaultValue = "${project.basedir}/src/main/resources")
    private File fxmlDirectory;

    /**
     * The root package of the builders, which is also the name of the builder module.
     */
    @Parameter(property = "fx2j.basePackage", defaultValue = "fx2j.builder")
    private String basePackage;

    /**
     * Glob patterns of the fxml files to generate builders for, relative to the fxml directory. All fxml files are
     * compiled when empty.
     */
    @Parameter
    private Set<String> includes = new HashSet<>();

    /**
     * Glob patterns of the fxml files not to generate builders for, relative to the fxml directory.
     */
    @Parameter
    private Set<String> excludes = new HashSet<>();

    /**
     * Whether fxml files that fail to compile fail the build. Otherwise they are skipped with a warning.
     */
    @Parameter(property = "fx2j.strict", defaultValue = "false")
    private boolean strict;

    /**
     * Whether the builders get a module descriptor when the project is a named module.
     */
    @Parameter(property = "fx2j.modularizeIfPossible", defaultValue = "true")
    private boolean modularizeIfPossible;

    /**
     * Whether every fxml file is recompiled, instead of only the fxml files affected by a change.
     */
    @Parameter(property = "fx2j.forceFullCompile", defaultValue = "false")
    private boolean forceFullCompile;

    /**
     * Skips the generation of the builders.
     */
    @Parameter(property = "fx2j.skip", defaultValue = "false")
    private boolean skip;
    /**
     * The directory the project's classes are compiled into. The project is a named module when it contains a
     * module-info.class.
     */
    @Parameter(defaultValue = "${project.build.outputDirectory}", readonly = true, required = true)
    private File projectClassesDirectory;

    /**
     * Creates the mojo. Maven injects the parameters.
     */
    public Fx2jCompileMojo() {}

    /**
     * The directory the builders are compiled into. It is owned by this goal, which deletes anything else in it.
     */
    @Parameter(defaultValue = "${project.build.directory}/fx2j-classes", required = true)
    private File builderClassesDirectory;

    /**
     * The directory the builder sources are generated into.
     */
    @Parameter(defaultValue = "${project.build.directory}/generated-sources/fx2j", required = true)
    private File generatedSourcesDirectory;

    /**
     * The directory the ServiceProvider file is generated into before it is copied to the builder class directory.
     */
    @Parameter(defaultValue = "${project.build.directory}/generated-resources/fx2j", required = true)
    private File generatedResourcesDirectory;

    /**
     * The directory the state of the incremental compilation is kept in.
     */
    @Parameter(defaultValue = "${project.build.directory}/fx2j", required = true)
    private File stateDirectory;

    /**
     * Generates the builders for the fxml files affected by the changes since the previous build and compiles them,
     * unless the goal is skipped.
     *
     * @throws MojoExecutionException if the builders cannot be generated or the compiler cannot be run
     * @throws MojoFailureException   if the fxml files or the generated builders fail to compile
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping fx2j");
            return;
        }

        try {
            compile();
        } catch (IOException exception) {
            throw new MojoExecutionException("Unable to generate the fx2j builders", exception);
        }
    }

    private void compile() throws IOException, MojoExecutionException, MojoFailureException {
        Path fxmlRoot = fxmlDirectory.toPath();
        Path builderClasses = builderClassesDirectory.toPath();
        Path sourceDirectory = generatedSourcesDirectory.toPath();
        Path resourceDirectory = generatedResourcesDirectory.toPath();
        Path stateFile = stateDirectory.toPath().resolve("incremental-state.bin");
        Path snapshotFile = stateDirectory.toPath().resolve("build-snapshot.bin");

        FxmlFileSelector selector = new FxmlFileSelector(includes, excludes);
        List<Path> allFxmlFiles = findFxmlFiles(fxmlRoot, selector);
        List<Path> compiledFxmlFiles = allFxmlFiles.stream()
                                                   .filter(file -> selector.isCompiled(relativePath(fxmlRoot, file)))
                                                   .toList();

        if (compiledFxmlFiles.isEmpty()) {
            getLog().info("No fxml files to compile");
            removeOutputs();
            return;
        }

        // The builders only get a module of their own when there is a project module for them to require. Without
        // one, trying to modularize would only fail and log a warning on every build.
        boolean modularize = modularizeIfPossible &&
                             Files.isRegularFile(projectClassesDirectory.toPath().resolve("module-info.class"));

        List<Path> classpath = compileClasspath();
        BuildSnapshot snapshot = BuildSnapshot.take(configuration(modularize), classpath, allFxmlFiles);
        Fx2jChanges changes = determineChanges(snapshot, snapshotFile, sourceDirectory, builderClasses,
                                               resourceDirectory);
        if (changes instanceof Fx2jChanges.Incremental incremental && incremental.isEmpty()) {
            getLog().info("The fx2j builders are up to date");
            return;
        }

        Fx2jIncrementalCompiler compiler = new Fx2jIncrementalCompiler(sourceDirectory, resourceDirectory, stateFile,
                                                                       basePackage, strict, modularize,
                                                                       new MavenFx2jLogger(getLog()));
        Fx2jCompileRequest request = new Fx2jCompileRequest(fxmlRoot, compiledFxmlFiles, classpath);
        Fx2jCompileResult result;
        try {
            result = compiler.compile(request, changes);
        } catch (Fx2jCompilationException exception) {
            throw new MojoFailureException(exception.getMessage(), exception);
        }

        if (result.fullCompilation()) {
            deleteRecursively(builderClasses);
        } else {
            for (String removedClass : result.removedClassNames()) {
                deleteClassFiles(builderClasses, removedClass);
            }
        }
        Files.createDirectories(builderClasses);

        BuilderJavaCompiler javaCompiler = new BuilderJavaCompiler(getLog());
        if (result.modular()) {
            // A module is compiled as a whole, since javac does not pick up the unchanged classes of the module being
            // compiled from the output directory
            javaCompiler.compile(listSourceFiles(sourceDirectory), classpath, sourceDirectory, builderClasses, release);
        } else {
            List<Path> dependencies = new ArrayList<>(classpath);
            dependencies.add(builderClasses);
            javaCompiler.compile(result.writtenSourceFiles(), dependencies, null, builderClasses, release);
        }
        copyServiceFile(resourceDirectory, builderClasses);

        // Only recorded once the builders are compiled, so a failed build is retried with the same changes
        snapshot.write(snapshotFile);
    }

    private static List<Path> findFxmlFiles(Path fxmlRoot, FxmlFileSelector selector) throws IOException {
        if (!Files.isDirectory(fxmlRoot)) {
            return List.of();
        }

        try (Stream<Path> files = Files.walk(fxmlRoot)) {
            return files.filter(Files::isRegularFile)
                        .filter(file -> selector.isFxmlFile(relativePath(fxmlRoot, file)))
                        .sorted()
                        .toList();
        }
    }

    private static String relativePath(Path root, Path file) {
        return root.relativize(file).toString().replace(File.separatorChar, '/');
    }

    /**
     * Removes everything a previous build generated, once there are no fxml files to compile anymore.
     */
    private void removeOutputs() throws IOException {
        deleteRecursively(builderClassesDirectory.toPath());
        deleteRecursively(generatedSourcesDirectory.toPath());
        deleteRecursively(generatedResourcesDirectory.toPath());
        deleteRecursively(stateDirectory.toPath());
    }

    private List<Path> compileClasspath() throws MojoExecutionException {
        try {
            return project.getCompileClasspathElements().stream().map(Path::of).toList();
        } catch (DependencyResolutionRequiredException exception) {
            throw new MojoExecutionException("Unable to resolve the compile classpath", exception);
        }
    }

    private String configuration(boolean modularize) {
        // Everything that affects what is generated. The plugin version covers changes to the processor itself.
        return String.join("|", pluginDescriptor.getVersion(), fxmlDirectory.getAbsolutePath(), basePackage,
                           Boolean.toString(strict), Boolean.toString(modularize), new TreeSet<>(includes).toString(),
                           new TreeSet<>(excludes).toString(), String.valueOf(release));
    }

    private Fx2jChanges determineChanges(BuildSnapshot snapshot, Path snapshotFile, Path sourceDirectory,
                                         Path builderClasses, Path resourceDirectory) throws IOException {
        if (forceFullCompile) {
            return new Fx2jChanges.Full("A full compilation is forced");
        }

        boolean classesMissing = listGeneratedClasses(sourceDirectory).stream()
                                                                      .anyMatch(className -> !Files.isRegularFile(
                                                                              classFile(builderClasses, className)));
        boolean serviceFileMissing = Files.isRegularFile(resourceDirectory.resolve(SERVICE_FILE)) &&
                                     !Files.isRegularFile(builderClasses.resolve(SERVICE_FILE));
        boolean moduleDescriptorMissing = Files.isRegularFile(sourceDirectory.resolve("module-info.java")) &&
                                          !Files.isRegularFile(builderClasses.resolve("module-info.class"));
        if (classesMissing || serviceFileMissing || moduleDescriptorMissing) {
            return new Fx2jChanges.Full("The compiled fx2j builders are missing");
        }

        return snapshot.changesSince(BuildSnapshot.read(snapshotFile));
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }

        try (Stream<Path> files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }
    }

    /**
     * Deletes the class file of a generated class and of the classes nested in it.
     */
    private static void deleteClassFiles(Path classes, String className) throws IOException {
        Path classFile = classFile(classes, className);
        Files.deleteIfExists(classFile);
        Path directory = classFile.getParent();
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }

        String nestedPrefix = classFile.getFileName().toString().replace(".class", "$");
        List<Path> nestedClassFiles = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(file -> file.getFileName().toString().startsWith(nestedPrefix))
                 .forEach(nestedClassFiles::add);
        }
        for (Path nestedClassFile : nestedClassFiles) {
            Files.deleteIfExists(nestedClassFile);
        }
    }

    private static List<Path> listSourceFiles(Path sourceDirectory) throws IOException {
        try (Stream<Path> files = Files.walk(sourceDirectory)) {
            return files.filter(Files::isRegularFile).filter(file -> file.toString().endsWith(".java")).toList();
        }
    }

    private static void copyServiceFile(Path resourceDirectory, Path builderClasses) throws IOException {
        Path generatedServiceFile = resourceDirectory.resolve(SERVICE_FILE);
        Path serviceFile = builderClasses.resolve(SERVICE_FILE);
        if (Files.isRegularFile(generatedServiceFile)) {
            Files.createDirectories(serviceFile.getParent());
            Files.copy(generatedServiceFile, serviceFile, StandardCopyOption.REPLACE_EXISTING);
        } else {
            Files.deleteIfExists(serviceFile);
        }
    }

    private static Set<String> listGeneratedClasses(Path sourceDirectory) throws IOException {
        if (!Files.isDirectory(sourceDirectory)) {
            return Set.of();
        }

        return listSourceFiles(sourceDirectory).stream()
                                               .map(file -> relativePath(sourceDirectory, file))
                                               .filter(path -> !path.equals("module-info.java"))
                                               .map(path -> path.substring(0, path.length() - ".java".length())
                                                                .replace('/', '.'))
                                               .collect(Collectors.toSet());
    }

    private static Path classFile(Path classes, String className) {
        return classes.resolve(className.replace('.', File.separatorChar) + ".class");
    }
}
