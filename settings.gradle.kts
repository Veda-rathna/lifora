pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central first (Central itself rate-limits busy networks), then Central
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central first (Central itself rate-limits busy networks), then Central
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "Lifora"
include(":app", ":desktop", ":ios", ":ios:kit")
