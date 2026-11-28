plugins {
    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.library)
    id("antlr")
}

dependencies {
    antlr(libs.antlr)
}

tasks.named("generateGrammarSource", AntlrTask::class) {
    arguments = arguments + listOf("-visitor", "-no-listener")
}

tasks.named("sourcesJar") {
    dependsOn += "generateGrammarSource"
}