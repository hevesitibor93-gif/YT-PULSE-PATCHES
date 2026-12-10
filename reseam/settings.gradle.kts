pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://git.reseam.app/api/packages/reseam/maven") {
            mavenContent { includeGroupAndSubgroups("app.reseam") }
        }
    }
}

plugins {
    // Match the engine used by Anddea RVX v5.0.0-dev.2.
    id("app.reseam.workspace") version "1.4.1"
}

rootProject.name = "yt-pulse"
