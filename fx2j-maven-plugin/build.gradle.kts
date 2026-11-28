plugins {
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.java)
    alias(libs.plugins.maven.plugin.development)
}

val mavenVersion = libs.versions.maven.get()

dependencies {
    implementation(project(":fx2j-compiler"))
    compileOnly(libs.maven.plugin.api)
    compileOnly(libs.maven.core)
    compileOnly(libs.maven.plugin.annotations)
    compileOnly(libs.javax.inject)
}

mavenPlugin {
    goalPrefix.set("fx2j")
    description.set("Compiles fxml files into Java builders that are used by the FX2JLoader at runtime")
}

// The integration tests run a real Maven build against the fx2j artifacts published into a repository under build
val mavenDistribution: Configuration by configurations.creating

dependencies {
    mavenDistribution(variantOf(libs.maven.distribution) {
        classifier("bin")
        artifactType("zip")
    })
}

val unpackMaven = tasks.register<Sync>("unpackMaven") {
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
