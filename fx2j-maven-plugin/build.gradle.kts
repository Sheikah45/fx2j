plugins {
    id("io.github.sheikah45.fx2j.conventions-publish")
    id("io.github.sheikah45.fx2j.conventions-java")
    id("org.gradlex.maven-plugin-development") version "1.0.3"
}

val mavenVersion = "3.9.11"

dependencies {
    implementation(project(":fx2j-compiler"))
    compileOnly("org.apache.maven:maven-plugin-api:$mavenVersion")
    compileOnly("org.apache.maven:maven-core:$mavenVersion")
    compileOnly("org.apache.maven.plugin-tools:maven-plugin-annotations:3.15.1")
    compileOnly("javax.inject:javax.inject:1")
}

mavenPlugin {
    goalPrefix.set("fx2j")
    description.set("Compiles fxml files into Java builders that are used by the FX2JLoader at runtime")
}

// The integration tests run a real Maven build against the fx2j artifacts published into a repository under build
val mavenDistribution: Configuration by configurations.creating

dependencies {
    mavenDistribution("org.apache.maven:apache-maven:$mavenVersion:bin@zip")
}

val unpackMaven by tasks.registering(Sync::class) {
    from({ zipTree(mavenDistribution.singleFile) })
    into(layout.buildDirectory.dir("maven-distribution"))
}

val testRepository = rootProject.layout.buildDirectory.dir("fx2j-test-repo")
val publishedProjects = listOf(":fx2j-api", ":fx2j-parser", ":fx2j-processor", ":fx2j-compiler", ":fx2j-maven-plugin")

tasks.test {
    dependsOn(unpackMaven)
    publishedProjects.forEach { dependsOn("$it:publishMavenPublicationToFx2jTestRepository") }
    val mavenHome = unpackMaven.map { it.destinationDir.resolve("apache-maven-$mavenVersion").absolutePath }
    val repositoryPath = testRepository.map { it.asFile.absolutePath }
    val fx2jVersion = project.version.toString()
    doFirst {
        systemProperty("fx2j.maven.home", mavenHome.get())
        systemProperty("fx2j.test.repository", repositoryPath.get())
        systemProperty("fx2j.version", fx2jVersion)
    }
    // Each Maven build is a separate process, so running them all at once mostly causes contention
    systemProperty("junit.jupiter.execution.parallel.enabled", false)
}
