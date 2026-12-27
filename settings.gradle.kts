pluginManagement {
    repositories {
        google()
        // The mirror named below, for the build's own tools.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central: same artifacts, and it keeps builds going when Central rate-limits.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "aurora"
include(":silo", ":app", ":touch", ":phone", ":phone-e2e", ":ios")
