import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    id("io.github.sheikah45.fx2j.conventions-java")
    id("org.openjfx.javafxplugin")
}

val libs = the<LibrariesForLibs>()

javafx {
    version = libs.versions.javafx.get()
}
