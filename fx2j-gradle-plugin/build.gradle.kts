import org.gradle.plugin.compatibility.compatibility

plugins {
    `maven-publish`

    alias(libs.plugins.gradle.plugin.publish)

    alias(libs.plugins.fx2j.conventions.publish)
    alias(libs.plugins.fx2j.conventions.java)
}

group = "io.github.sheikah45.fx2j"

dependencies {
    implementation(project(":fx2j-compiler"))
    implementation(gradleApi())
}

gradlePlugin {
    website.set(providers.gradleProperty("project_website"))
    vcsUrl.set(providers.gradleProperty("project_vcs"))

    plugins {
        create("fx2jPlugin") {
            id = "io.github.sheikah45.fx2j"
            implementationClass = "io.github.sheikah45.fx2j.gradle.plugin.Fx2jPlugin"
            displayName = project.property("project_display_name").toString()
            description = project.property("project_description").toString()
            tags.set(listOf("fx2j", "javafx", "fxml", "aot"))

            compatibility {
                features {
                    isolatedProjects = true
                    configurationCache = true
                }
            }
        }
    }
}

// A single TestKit directory for every test build, so external plugins and dependencies are only downloaded once
val testKitDirectory = layout.buildDirectory.dir("test-kit")

tasks.test {
    val testKitPath = testKitDirectory.map { it.asFile.absolutePath }
    doFirst {
        systemProperty("fx2j.testkit.dir", testKitPath.get())
    }
}

afterEvaluate {
    tasks.named<Sign>("signPluginMavenPublication") {
        this.enabled = false
    }
    tasks.named<PublishToMavenRepository>("publishPluginMavenPublicationToMavenRepository").configure {
        this.enabled = false
    }
    tasks.named<PublishToMavenLocal>("publishPluginMavenPublicationToMavenLocal").configure {
        this.enabled = false
    }

    publishing.publications {
        this.named<MavenPublication>("fx2jPluginPluginMarkerMaven").configure {
            this.pom {
                name.set(project.property("project_display_name").toString())
                description.set(project.property("project_description").toString())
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