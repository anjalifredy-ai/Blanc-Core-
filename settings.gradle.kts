pluginManagement {
    repositories {
        google()
        // Mirror of Maven Central: GitHub runners often get HTTP 429 from Central itself.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "blanc-core"

include(":core", ":app")
