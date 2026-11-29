package io.github.sheikah45.fx2j.gradle.plugin;

import org.gradle.api.NamedDomainObjectProvider;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.ConfigurationContainer;
import org.gradle.api.file.FileCollection;
import org.gradle.api.file.ProjectLayout;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.Delete;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

import java.io.File;
import java.util.Map;
import java.util.Set;

/**
 * Compiles the fxml files of a Java project into fx2j builders. It only configures the project once the {@code java}
 * plugin is applied.
 * <p>
 * It registers:
 * <ul>
 *     <li>the {@code fx2j} extension, see {@link Fx2jPluginExtension}</li>
 *     <li>the {@code fx2j} source set, whose source directories the builder sources and the ServiceProvider file are
 *     generated into. Its classpaths are those of the base source set plus the base source set's output</li>
 *     <li>the {@code compileFx2j} task, see {@link CompileFx2jTask}, which compiles the fxml files in the resource
 *     directory of the base source set against its compile classpath and classes. The {@code fx2j} source set is
 *     compiled after it</li>
 *     <li>the {@code fx2jJar} task, which packages the compiled builders into a jar with the {@code fx2j} classifier,
 *     using the base package as Automatic-Module-Name. {@code build} depends on it</li>
 *     <li>the {@code cleanFx2j} task, which deletes the generated sources and resources. {@code clean} depends on
 *     it</li>
 * </ul>
 * <p>
 * The builders are made available to the application at runtime by adding the output of the {@code fx2j} source set to
 * the runtime classpath of the base source set and the builder jar to its runtimeOnly configuration.
 */
@SuppressWarnings("unused")
public class Fx2jPlugin implements Plugin<Project> {

    private static final String FX2J = "fx2j";

    /**
     * Creates the plugin. Gradle instantiates it when it is applied.
     */
    public Fx2jPlugin() {}

    @Override
    public void apply(Project project) {

        Fx2jPluginExtension extension = project.getExtensions().create(FX2J, Fx2jPluginExtension.class);
        extension.getBaseSourceSetName().convention("main");
        extension.getBasePackage().convention("fx2j.builder");
        extension.getStrict().convention(false);
        extension.getModularizeIfPossible().convention(true);
        extension.getForceFullCompile().convention(false);
        extension.getExcludes().convention(Set.of());
        extension.getIncludes().convention(Set.of());
        project.getPluginManager().withPlugin("java", javaPlugin -> configureJavaProject(project, extension));
    }

    private static void configureJavaProject(Project project, Fx2jPluginExtension extension) {

        ProjectLayout layout = project.getLayout();
        JavaPluginExtension javaPluginExtension = project.getExtensions().getByType(JavaPluginExtension.class);
        SourceSetContainer sourceSets = javaPluginExtension.getSourceSets();
        ConfigurationContainer configurations = project.getConfigurations();

        Provider<SourceSet> baseSourceSetProvider = extension.getBaseSourceSetName().map(sourceSets::getByName);
        Provider<Configuration> baseCompileClassPathConfiguration = baseSourceSetProvider.map(
                                                                                                 SourceSet::getCompileClasspathConfigurationName)
                                                                                         .map(configurations::getByName);
        Provider<Configuration> baseRuntimeClassPathConfiguration = baseSourceSetProvider.map(
                                                                                                 SourceSet::getRuntimeClasspathConfigurationName)
                                                                                         .map(configurations::getByName);


        TaskContainer tasks = project.getTasks();
        TaskProvider<CompileFx2jTask> compileFxmlTask = tasks.register("compileFx2j", CompileFx2jTask.class);

        NamedDomainObjectProvider<SourceSet> fx2jSourceSet = sourceSets.register(FX2J, sourceSet -> {
            SourceSet baseSourceSet = baseSourceSetProvider.get();
            FileCollection baseSourceSetOutput = baseSourceSet.getOutput();

            FileCollection compileClasspath = baseSourceSet.getCompileClasspath().plus(baseSourceSetOutput);
            sourceSet.setCompileClasspath(compileClasspath);

            FileCollection runtimeClasspath = baseSourceSet.getRuntimeClasspath().plus(baseSourceSetOutput);
            sourceSet.setRuntimeClasspath(runtimeClasspath);

            configurations.named(sourceSet.getCompileClasspathConfigurationName(),
                                 configuration -> configuration.extendsFrom(baseCompileClassPathConfiguration.get()));
            configurations.named(sourceSet.getRuntimeClasspathConfigurationName(),
                                 configuration -> configuration.extendsFrom(baseRuntimeClassPathConfiguration.get()));
            baseSourceSet.setRuntimeClasspath(baseSourceSet.getRuntimeClasspath()
                                                           .plus(project.files(sourceSet.getOutput())));

            tasks.named(sourceSet.getCompileJavaTaskName()).configure(task -> task.dependsOn(compileFxmlTask));
            tasks.named(sourceSet.getProcessResourcesTaskName()).configure(task -> task.dependsOn(compileFxmlTask));
        });

        compileFxmlTask.configure(task -> {
            task.setGroup(FX2J);
            task.dependsOn(Set.of(baseSourceSetProvider.map(SourceSet::getCompileJavaTaskName)));
            task.getExcludes().set(extension.getExcludes());
            task.getIncludes().set(extension.getIncludes());
            task.getStrict().set(extension.getStrict());
            task.getModularizeIfPossible().set(extension.getModularizeIfPossible());
            task.getForceFullCompile().set(extension.getForceFullCompile());

            task.getFxmlBuilderPackage().set(extension.getBasePackage());

            task.getClassPathFiles()
                .from(baseSourceSetProvider.map(SourceSet::getCompileClasspath),
                      baseSourceSetProvider.map(sourceSet -> sourceSet.getOutput().getClassesDirs()));
            task.getFxmlResourceDirectory()
                .set(layout.dir(
                        baseSourceSetProvider.map(sourceSet -> singleSourceDirectory(sourceSet.getResources()))));

            task.getSourceOutputDirectory()
                .set(layout.dir(fx2jSourceSet.map(sourceSet -> singleSourceDirectory(sourceSet.getJava()))));
            task.getGeneratedResourceDirectory()
                .set(layout.dir(fx2jSourceSet.map(sourceSet -> singleSourceDirectory(sourceSet.getResources()))));
            task.getIncrementalStateFile()
                .set(layout.getBuildDirectory().file("fx2j/" + task.getName() + "/incremental-state.bin"));
        });

        TaskProvider<Jar> fx2jJarTask = tasks.register(fx2jSourceSet.map(SourceSet::getJarTaskName)
                                                                    .get(), Jar.class, task -> {
            task.setGroup(FX2J);
            task.dependsOn(fx2jSourceSet.map(SourceSet::getClassesTaskName));
            task.from(fx2jSourceSet.map(SourceSet::getOutput));
            task.manifest(manifest -> manifest.attributes(Map.of("Automatic-Module-Name", extension.getBasePackage())));
            task.getArchiveClassifier().set(FX2J);
        });

        // Waiting for the project to be evaluated keeps baseSourceSetName configurable from the build script
        project.afterEvaluate(evaluated -> evaluated.getDependencies()
                                                    .add(baseSourceSetProvider.get()
                                                                              .getRuntimeOnlyConfigurationName(),
                                                         layout.files(fx2jJarTask.flatMap(
                                                                 Jar::getArchiveFile))));

        TaskProvider<Delete> cleanFx2jTask = tasks.register("cleanFx2j", Delete.class, task -> {
            task.setGroup(FX2J);
            task.delete(fx2jSourceSet.map(SourceSet::getAllSource));
        });

        tasks.named("build").configure(build -> build.dependsOn(fx2jJarTask));
        tasks.named("clean").configure(clean -> clean.dependsOn(cleanFx2jTask));
    }

    private static File singleSourceDirectory(SourceDirectorySet sourceDirectorySet) {
        return sourceDirectorySet.getSourceDirectories().getSingleFile();
    }
}
