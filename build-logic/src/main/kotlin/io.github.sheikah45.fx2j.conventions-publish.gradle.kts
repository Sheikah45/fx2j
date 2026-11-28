import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

plugins {
    java
    signing
    `maven-publish`
    publishing
}

group = "io.github.sheikah45.fx2j"

val buildTimeAndDate: OffsetDateTime by lazy {
    OffsetDateTime.now()
}
val buildDate: String by lazy {
    DateTimeFormatter.ofPattern("yyyy-MM-dd").format(buildTimeAndDate)
}
val buildTime: String by lazy {
    DateTimeFormatter.ofPattern("HH:mm:ss.SSSZ").format(buildTimeAndDate)
}

// The build date and time change on every build. Ignoring them keeps rebuilt jars from invalidating the up-to-date
// checks and build cache entries of every task with the jars on its classpath, such as the tests.
normalization {
    runtimeClasspath {
        metaInf {
            ignoreAttribute("Build-Date")
            ignoreAttribute("Build-Time")
        }
    }
}

tasks.withType<Jar> {
    manifest {
        attributes(
            "Created-By" to "${System.getProperty("java.version")} (${System.getProperty("java.vendor")} ${
                System.getProperty(
                    "java.vm.version"
                )
            })",
            "Build-Date" to buildDate,
            "Build-Time" to buildTime,
            "Specification-Title" to project.name,
            "Specification-Version" to project.version,
            "Implementation-Title" to project.name,
            "Implementation-Version" to project.version
        )
    }
    metaInf {
        from(files(rootProject.rootDir)) {
            include("LICENSE*")
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name.set(providers.gradleProperty("project_display_name"))
                description.set(providers.gradleProperty("project_description"))
                url.set(providers.gradleProperty("project_website"))
                issueManagement {
                    system.set("GitHub")
                    url.set(providers.gradleProperty("project_issues"))
                }
                scm {
                    url.set(providers.gradleProperty("project_website"))
                    connection.set(providers.gradleProperty("project_vcs").map { "scm:git:$it" })
                    developerConnection.set("scm:git:git@github.com:sheikah45/fx2j.git")
                }
                licenses {
                    license {
                        name.set("The MIT License (MIT)")
                        url.set("https://www.opensource.org/licenses/mit-license.php")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("Sheikah45")
                        name.set("Sheikah45")
                        organization {
                            name.set("Personal")
                            url.set("https://github.com/Sheikah45")
                        }
                    }
                }
            }
        }
    }
}

publishing {
    repositories {
        maven {
            url = uri("https://ossrh-staging-api.central.sonatype.com/service/local/staging/deploy/maven2/")
            credentials {
                username = providers.gradleProperty("sonatypeUsername").orNull
                password = providers.gradleProperty("sonatypePassword").orNull
            }
        }
        // Used by the Maven plugin integration tests
        maven {
            name = "fx2jTest"
            url = uri(rootProject.layout.buildDirectory.dir("fx2j-test-repo"))
        }
    }
}