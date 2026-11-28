plugins {
    `java-library`
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.javafx)
}

dependencies {
    implementation(project(":fx2j-processor"))
}

// The tests compile fxml files that use JavaFX classes
javafx {
    modules = listOf("javafx.controls")
    configuration = "testImplementation"
}
