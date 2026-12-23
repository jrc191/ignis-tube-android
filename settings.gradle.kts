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
        // Solo para InnerTubeX y QuackJS (YouTube), que se publican ahí. Nada más sale de JitPack.
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.MetrolistGroup.innertubex")
                includeGroup("com.github.MetrolistGroup.quackjs")
            }
        }
    }
}
rootProject.name = "IgnisTube"
// :nucleo = dominio (Kotlin puro) · :motor = reproductor y DSP · :enlinea = YouTube Music · :reproductor = app del móvil
// · :tele = app de Google TV · :escritorio = app de Windows.
include(":nucleo", ":motor", ":enlinea", ":reproductor", ":tele", ":escritorio")
