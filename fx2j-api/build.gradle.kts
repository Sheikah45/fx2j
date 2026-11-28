plugins {
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.library)
}

javafx {
    modules = listOf("javafx.fxml")
    configuration = "compileOnly"
}

// javac needs the JavaFX classes to read the type annotations on Fx2jLoader's fields when compiling the tests
configurations.testCompileOnly {
    extendsFrom(configurations.compileOnly.get())
}
