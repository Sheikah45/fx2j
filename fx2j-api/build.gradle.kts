plugins {
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.library)
}

javafx {
    modules = listOf("javafx.fxml")
    configuration = "compileOnly"
}

