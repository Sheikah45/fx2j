# FX2J - FXML to Java Builder

FX2J is a build-time post-processor that converts FXML files into Java builder source files.

Each generated builder is plain Java that constructs the same view the FXML file describes, so views can be loaded
without parsing XML or using reflection at runtime. Builders are loaded through the `Fx2jLoader`, a drop-in
replacement for the `FXMLLoader`.

## Requirements

* Java 21 or newer
* JavaFX

## Modules

| Module               | Description                                                                  |
|----------------------|------------------------------------------------------------------------------|
| `fx2j-api`           | Runtime library providing the `Fx2jLoader` and the builder interfaces        |
| `fx2j-parser`        | Parses FXML files into a model of their elements, attributes and expressions |
| `fx2j-processor`     | Turns parsed FXML files into Java builder source files                       |
| `fx2j-compiler`      | Incremental compiler that selects the FXML files and drives the processor    |
| `fx2j-gradle-plugin` | Gradle plugin that generates, compiles and packages the builders             |
| `fx2j-maven-plugin`  | Maven plugin that generates, compiles and packages the builders              |

## FXML Specification

FX2J follows the FXML specification as found on the openjfx
website at https://openjfx.io/javadoc/21/javafx.fxml/javafx/fxml/doc-files/introduction_to_fxml.html

### Not Yet Implemented

The following aspects are not yet implemented from the spec:

* Location resolution (`@` prefixed attribute values)
* Event handler references (`onAction="$handler"`)
* Resource resolution (`%` prefixed attribute values) for non `String` properties
* The modulo operator in expression bindings
* `fx:reference` elements with attributes or child elements

### Not Planned

The following aspects are not planned to be implemented from the spec:

* Custom builder factories
* Scripts, including script event handlers

### Limitations

Since the builder source files do not use reflection and are in a separate module
all fields intended to be set from the fxml file must have an appropriately named
setter or must be publicly accessible. `@FXML` annotations are not sufficient and will result
in a failure to compile the fxml file.

Additionally, the controller class must be fully specified at compile time to ensure
proper processing. This can be done by using the `fx:controller` attribute in the root of the
view graph or by adding a `<?fx2jControllerType com.example.MyController?>` processing instruction which specifies the
fully qualified name of the upper bound for the controller class.

## Usage

### Runtime

To use the FX2J provided builder files at runtime you must add the api module as a dependency of your application.

#### Gradle

```kotlin
dependencies {
    implementation("io.github.sheikah45.fx2j:fx2j-api:${version}")
}
```

#### Maven

```xml

<dependencies>
    <dependency>
        <groupId>io.github.sheikah45.fx2j</groupId>
        <artifactId>fx2j-api</artifactId>
        <version>${version}</version>
    </dependency>
</dependencies>
```

The `Fx2jLoader` is provided as a direct `FXMLLoader` replacement. It is responsible for determining which builder to
use and, if a matching builder cannot be found, it falls back to the `FXMLLoader` if it is available on the
class/module path.

```java
Fx2jLoader loader = new Fx2jLoader();
loader.

setLocation(HelloApplication .class.getResource("hello-view.fxml"));
Parent root = loader.load();
```

All views should be constructed through the `Fx2jLoader` as the exact interface and implementation of the builder
classes are considered an internal detail and may change between versions.

### Build Time

FX2J outputs all of your FXML Java builders into their own separate module that is added as a runtime dependency of
your application. The module provides an implementation of the `Fx2jBuilderFinder`, which is loaded as a
ServiceProvider and used by the `Fx2jLoader` at runtime to select a builder based on the provided url location.

FX2J provides a Gradle plugin and a Maven plugin to assist in configuration of the build process.

#### Gradle Plugin Configuration

Apply the plugin to the project that contains the fxml files:

```kotlin
plugins {
  id("io.github.sheikah45.fx2j") version "${version}"
}
```

The gradle plugin is designed to compile fxml files in the resources directory of the main sourceSet. It adds
its own `fx2j` sourceSet which will be the output location for the builder source files.

It adds the `compileFx2j` task which is responsible for using the compiled output of the main sourceSet to produce the
builder source files. The `compileFx2jJava` task compiles those source files into byte code and the `fx2jJar` task
packages them into the jar that the plugin adds as a runtimeOnly dependency to your application. The `cleanFx2j` task
removes the generated sources and runs as part of `clean`.

The `compileFx2j` task is incremental. When fxml files change, it regenerates the builders for the changed files and for
the files that include them through `fx:include`. When the API of classes compiled in the project changes, it only
regenerates the builders of the fxml files that used those classes, directly or through their supertypes and member
signatures. Changes to jars on the classpath, to the classpath entries or to the plugin configuration regenerate every
builder. Run `gradle compileFx2j --rerun` to regenerate every builder once, or set `forceFullCompile = true` to always
do so.

The following additional configuration is available for the plugin:

```kotlin
fx2j {
  // The name of the source set that contains the fxml
  baseSourceSetName = "main"
  // The root package for your builder files. Sub packages are derived from the directory structure relative to the resources root
  basePackage = "fx2j.builder"
  // A set of path matchers for which only matching fxml files will be included. By default all fxml files in the resources directory are included
  includes = mutableSetOf()
  // A set of path matchers for which matching fxml files should be excluded from compilation
  excludes = mutableSetOf()
  // Indicates if fx2j builder compilation errors should fail the build. Defaults to false so only a warning is produced
  strict = false
  // Attempt to create the jar as a module. This may fail if any non module jars are on the module path
  modularizeIfPossible = true
  // Regenerate every builder whenever compileFx2j runs, instead of only the builders affected by a change
  forceFullCompile = false
}
```

#### Maven Plugin Configuration

Like the gradle plugin, the maven plugin outputs the builders into their own separate module. Its `compile` goal runs in
the `process-classes` phase, since it uses the compiled classes of the project to produce the builders. It generates the
builder sources into `target/generated-sources/fx2j` and compiles them, together with the ServiceProvider file, into
`target/fx2j-classes`. Its `jar` goal packages them into `target/${finalName}-fx2j.jar` and attaches that jar to the
project with the `fx2j` classifier, so it is installed and deployed alongside the project's own jar.

When the project is a named module, the builders get a module descriptor of their own. That module is named after the
base package, requires the project's module and provides the builder finder. The project's module has to export the
packages the fxml files reference. When the project is not a named module, the jar can be used on the classpath and
declares the base package as its `Automatic-Module-Name`.

Maven cannot add the jar to the project's own runtime classpath, as the gradle plugin does. Add it to the module path or
classpath your application is run with, or depend on it from the projects that use your application:

```xml

<dependency>
    <groupId>${project.groupId}</groupId>
    <artifactId>${project.artifactId}</artifactId>
    <version>${project.version}</version>
    <classifier>fx2j</classifier>
    <scope>runtime</scope>
</dependency>
```

The `compile` goal is incremental in the same way as the gradle plugin. It records the content of the fxml files and of
the classes in the project's output directories, and only regenerates the builders affected by a change. As classes are
compared by content rather than by their API, a change to a method body regenerates the builders of the fxml files that
use that class. Changes to dependency jars or to the plugin configuration regenerate every builder. For a modular
project the builder module is always recompiled as a whole, while only the affected builders are regenerated.

```xml

<plugin>
    <groupId>io.github.sheikah45.fx2j</groupId>
    <artifactId>fx2j-maven-plugin</artifactId>
    <version>${version}</version>
    <executions>
        <execution>
            <goals>
                <goal>compile</goal>
                <goal>jar</goal>
            </goals>
        </execution>
    </executions>
    <configuration>
        <!-- The directory that contains the fxml. Defaults to src/main/resources -->
        <fxmlDirectory>${project.basedir}/src/main/resources</fxmlDirectory>
        <!-- The root package for your builder files and the name of the builder module. Sub packages are derived from the directory structure relative to the fxml directory -->
        <basePackage>fx2j.builder</basePackage>
        <!-- Path matchers for which only matching fxml files will be included. By default all fxml files are included -->
        <includes/>
        <!-- Path matchers for which matching fxml files should be excluded from compilation -->
        <excludes/>
        <!-- Indicates if fx2j builder compilation errors should fail the build. Defaults to false so only a warning is produced -->
        <strict>false</strict>
        <!-- Give the builders a module descriptor when the project is a named module -->
        <modularizeIfPossible>true</modularizeIfPossible>
      <!-- Regenerate every builder instead of only the builders affected by a change -->
        <forceFullCompile>false</forceFullCompile>
      <!-- Skip the generation of the builders -->
        <skip>false</skip>
    </configuration>
</plugin>
```

Except for `includes` and `excludes`, each option can also be set as a user property prefixed with `fx2j.`, for example
`-Dfx2j.skip=true` or `-Dfx2j.forceFullCompile=true`.

## Examples

The repository contains an example application for each build tool:

* [`examples/gradle`](examples/gradle) uses the Gradle plugin through an included build of this repository. Run it
  with `./gradlew -p examples/gradle run` from the repository root.
* [`examples/maven`](examples/maven) uses the Maven plugin. First install the fx2j artifacts by running
  `./gradlew publishToMavenLocal` in the repository root, then run it with `mvn process-classes exec:exec` from the
  `examples/maven` directory.

## Building

The project is built with Gradle:

```shell
./gradlew build
```

Use `./gradlew publishToMavenLocal` to install the artifacts into the local Maven repository.

## License

FX2J is licensed under the [MIT License](LICENSE).
