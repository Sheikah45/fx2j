plugins {
    `kotlin-dsl`
}

group = "io.github.sheikah45.fx2j"

repositories {
    gradlePluginPortal()
}

dependencies {
    implementation(libs.test.logger.gradle.plugin)
    implementation(libs.javafx.gradle.plugin)
    implementation(libs.errorprone.gradle.plugin)
    implementation(libs.nullaway.gradle.plugin)
    // Exposes the generated catalog accessors so the convention plugins can use them through LibrariesForLibs
    implementation(files(libs.javaClass.superclass.protectionDomain.codeSource.location))
}