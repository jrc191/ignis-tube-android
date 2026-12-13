pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "IgnisTube"
// :nucleo = dominio (Kotlin puro) · :motor = reproductor y DSP · :reproductor = app del móvil. La app de TV usará los dos primeros.
include(":nucleo", ":motor", ":reproductor")
