plugins {
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.library)
}

dependencies {
    implementation(project(":fx2j-api"))
    implementation(project(":fx2j-parser"))
    implementation(libs.javapoet)
}

javafx {
    modules = listOf("javafx.fxml", "javafx.controls", "javafx.graphics")
    configuration = "testImplementation"
}