import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    `java-library`
    id("io.github.sheikah45.fx2j.conventions-javafx")
}

val libs = the<LibrariesForLibs>()

dependencies {
    compileOnlyApi(libs.jspecify)
}