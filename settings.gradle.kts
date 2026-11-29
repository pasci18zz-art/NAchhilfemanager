pluginManagement {
    repositories {
        google()
        // Offizieller Google-Spiegel von Maven Central (zuverlässiger in eingeschränkten Netzen)
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "Nachhilfemanager"
include(":app")
include(":skizze")
