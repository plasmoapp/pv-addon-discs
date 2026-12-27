import org.gradle.kotlin.dsl.withType
import xyz.jpenilla.runpaper.task.RunServer
import java.net.URI

plugins {
    alias(libs.plugins.runpaper)
    alias(libs.plugins.pluginyml)
    alias(libs.plugins.crowdin)
    id("su.plo.voice.plugin.relocate-kotlin")
    id("su.plo.voice.plugin.java-templates")
    `maven-publish`
}

base.archivesName = rootProject.name

dependencies {
    api(libs.pv)
    api(libs.pv.lavaplayer)

    shadow(project(":core")) { isTransitive = false }
    shadow(project(":nms:1.21", "shadow")) { isTransitive = false }
    shadow(project(":nms:1.21.3", "shadow")) { isTransitive = false }
    shadow(project(":nms:1.21.5", "shadow")) { isTransitive = false }
    shadow(project(":nms:26.3", "shadow")) { isTransitive = false }
    shadow(project(":nms:26.4", "shadow")) { isTransitive = false }
    compileOnly(libs.paper.v12100)

    shadow(platform(libs.koin.bom)) {
        exclude("org.jetbrains.kotlin")
    }
    shadow(libs.koin.core) {
        exclude("org.jetbrains.kotlin")
    }
    shadow(libs.reflectionremapper)
}

crowdin {
    url = URI.create("https://github.com/plasmoapp/plasmo-voice-crowdin/archive/refs/heads/addons.zip").toURL()
    sourceFileName = "server/discs.toml"
    resourceDir = "discs/languages"
    createList = true
}

tasks {
    processResources {
        filteringCharset = Charsets.UTF_8.name() // We want UTF-8 for everything
    }

    shadowJar {
        configurations = listOf(project.configurations.shadow.get())

        mustRunAfter(jar)

        archiveBaseName.set(rootProject.name)
        archiveClassifier.set("")
        archiveAppendix.set("")

        manifest.attributes("paperweight-mappings-namespace" to "mojang")

        listOf(
            "co.touchlab",
            "org.koin",
            "xyz.jpenilla",
            "net.fabricmc",
        ).forEach {
            relocate(it, "${project.group}.libraries.$it")
        }
    }

    withType<RunServer>().configureEach {
        javaLauncher = project.javaToolchains.launcherFor {
            languageVersion = JavaLanguageVersion.of(25)
        }
        minecraftVersion("26.4.1")

        downloadPlugins {
            modrinth("plasmo-voice", "paper-${libs.versions.pv.asProvider().get()}")
            modrinth("pv-addon-lavaplayer-lib", libs.versions.pv.lavaplayer.get())
            modrinth("packetevents", "${libs.versions.packet.events.get()}+spigot")
        }
    }

    build {
        dependsOn(shadowJar)
    }

    java {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
        withSourcesJar()
    }

    named<Jar>("sourcesJar") {
        from(project(":core").layout.projectDirectory.dir("src/main/kotlin"))
    }
}

shadow {
    addShadowVariantIntoJavaComponent = false
}

listOf("apiElements", "runtimeElements").forEach { configurationName ->
    configurations[configurationName].outgoing {
        artifacts.clear()
        artifact(tasks.shadowJar)
    }
}

configure<PublishingExtension> {
    publications.create<MavenPublication>("paper") {
        groupId = "su.plo.voice.addon"
        artifactId = "discs-paper"

        from(components["java"])
    }

    repositories {
        if (version.toString().contains("SNAPSHOT")) {
            maven("https://repo.plasmoverse.com/snapshots") {
                name = "PlasmoVerseSnapshots"

                credentials {
                    username = System.getenv("MAVEN_USERNAME")
                    password = System.getenv("MAVEN_PASSWORD")
                }
            }
        } else {
            maven("https://repo.plasmoverse.com/releases") {
                name = "PlasmoVerseReleases"

                credentials {
                    username = System.getenv("MAVEN_USERNAME")
                    password = System.getenv("MAVEN_PASSWORD")
                }
            }
        }
    }
}

bukkit {
    load = net.minecrell.pluginyml.bukkit.BukkitPluginDescription.PluginLoadOrder.STARTUP
    main = "${group}.DiscsPlugin"
    name = rootProject.name
    apiVersion = "1.21"
    authors = listOf("KPidS", "Apehum")

    depend = listOf("PlasmoVoice", "packetevents", "pv-addon-lavaplayer-lib")

    foliaSupported = true

    commands {
        register("disc") {}
    }
}

runPaper.folia.registerTask {
    minecraftVersion("26.2")
    runDirectory = project.layout.projectDirectory.dir("run-folia")
}
