pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenLocal()
        mavenCentral()
        maven("https://jitpack.io/")
        maven("https://repo.plasmoverse.com/snapshots")
        maven("https://repo.plasmoverse.com/releases")
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.kikugie.dev/snapshots")
    }
}

rootProject.name = "pv-addon-discs"

plugins {
    id("dev.kikugie.stonecutter") version "0.7.11"
}


include("core")
include("plugin")

include("nms")

stonecutter {
    kotlinController = true
    centralScript = "build.gradle.kts"

    create("nms") {
        versions("1.21", "1.21.3", "1.21.5", "26.3", "26.4")
        vcsVersion = "1.21"
    }
}
