import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway
import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    java
    jacoco
    id("com.adarshr.test-logger")
    id("net.ltgt.errorprone")
    id("net.ltgt.nullaway")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21

    withJavadocJar()
    withSourcesJar()
}

repositories {
    mavenCentral()
}

val libs = the<LibrariesForLibs>()

dependencies {
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway.api)

    compileOnly(libs.jspecify)
    testCompileOnly(libs.jspecify)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

nullaway {
    jspecifyMode = true
    onlyNullMarked = true
}

tasks.withType<JavaCompile>().configureEach {
    options.errorprone {
        disableWarningsInGeneratedCode = true
        nullaway {
            error()
            treatGeneratedAsUnannotated = true
        }
    }
}

tasks.test {
    useJUnitPlatform()
    systemProperties = mapOf("junit.jupiter.execution.parallel.enabled" to true)
}

tasks.jacocoTestReport {
    reports {
        xml.required.set(true)
    }
}

testlogger {
    showSimpleNames = true
    showPassed = false
    showSkipped = false
}