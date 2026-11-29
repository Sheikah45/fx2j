package io.github.sheikah45.fx2j.maven.plugin;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.MavenProjectHelper;

import javax.inject.Inject;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Packages the builders compiled by the {@code compile} goal into a separate jar and attaches it to the project with
 * the {@code fx2j} classifier, so it is installed and deployed alongside the project's own jar.
 * <p>
 * The jar has to be on the module path or classpath of the application at runtime, next to the application itself.
 */
@Mojo(name = "jar", defaultPhase = LifecyclePhase.PACKAGE, threadSafe = true)
public class Fx2jJarMojo extends AbstractMojo {

    private final MavenProjectHelper projectHelper;
    /**
     * The project the jar is attached to.
     */
    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;
    /**
     * The directory the {@code compile} goal compiled the builders into.
     */
    @Parameter(defaultValue = "${project.build.directory}/fx2j-classes", required = true)
    private File builderClassesDirectory;

    /**
     * The directory the jar is written to.
     */
    @Parameter(defaultValue = "${project.build.directory}", required = true)
    private File outputDirectory;

    /**
     * The name of the jar, without the classifier and extension.
     */
    @Parameter(defaultValue = "${project.build.finalName}", required = true)
    private String finalName;

    /**
     * The classifier the jar is attached with.
     */
    @Parameter(property = "fx2j.classifier", defaultValue = "fx2j", required = true)
    private String classifier;

    /**
     * The root package of the builders, used as the module name when the builders have no module descriptor.
     */
    @Parameter(property = "fx2j.basePackage", defaultValue = "fx2j.builder")
    private String basePackage;

    /**
     * Skips packaging the builders.
     */
    @Parameter(property = "fx2j.skip", defaultValue = "false")
    private boolean skip;

    /**
     * Creates the goal.
     *
     * @param projectHelper attaches the jar to the project
     */
    @Inject
    public Fx2jJarMojo(MavenProjectHelper projectHelper) {
        this.projectHelper = projectHelper;
    }

    /**
     * Packages the builders into a jar and attaches it to the project, unless the goal is skipped or there are no
     * builders.
     *
     * @throws MojoExecutionException if the jar cannot be written
     */
    @Override
    public void execute() throws MojoExecutionException {
        if (skip) {
            getLog().info("Skipping fx2j");
            return;
        }

        Path builderClasses = builderClassesDirectory.toPath();
        if (!Files.isDirectory(builderClasses)) {
            getLog().info("No fx2j builders to package");
            return;
        }

        Path jar = outputDirectory.toPath().resolve("%s-%s.jar".formatted(finalName, classifier));
        try {
            writeJar(builderClasses, jar);
        } catch (IOException exception) {
            throw new MojoExecutionException("Unable to package the fx2j builders", exception);
        }

        projectHelper.attachArtifact(project, "jar", classifier, jar.toFile());
        getLog().info("Packaged the fx2j builders into %s".formatted(jar));
    }

    private void writeJar(Path builderClasses, Path jar) throws IOException {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        // Matches the module name of the generated module descriptor, for when the builders have none
        attributes.putValue("Automatic-Module-Name", basePackage);

        List<Path> files;
        try (Stream<Path> paths = Files.walk(builderClasses)) {
            files = paths.filter(path -> !path.equals(builderClasses)).sorted().toList();
        }

        Files.createDirectories(jar.getParent());
        try (OutputStream outputStream = Files.newOutputStream(jar);
             JarOutputStream jarOutputStream = new JarOutputStream(outputStream, manifest)) {
            for (Path file : files) {
                String name = builderClasses.relativize(file).toString().replace(File.separatorChar, '/');
                if (Files.isDirectory(file)) {
                    jarOutputStream.putNextEntry(new JarEntry(name + "/"));
                } else {
                    jarOutputStream.putNextEntry(new JarEntry(name));
                    Files.copy(file, jarOutputStream);
                }
                jarOutputStream.closeEntry();
            }
        }
    }
}
