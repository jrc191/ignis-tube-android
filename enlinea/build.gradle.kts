// YouTube Music de Ignis Tube: búsqueda y audio con InnerTubeX. Implementa las interfaces en línea de :nucleo; la app
// no ve nada de InnerTubeX.
plugins {
    id("com.android.library")
}

android {
    namespace = "dev.arranque.musica.enlinea"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// La de InnerTubeX va fijada a un commit (como en Metrolist): YouTube cambia a menudo y hay que subirla a mano.
val innerTubeX = "96a4731632ef132eee52c8bdfd028c2dd62e194a"
val ktor = "3.6.2"

dependencies {
    api(project(":nucleo"))
    implementation("com.github.MetrolistGroup.innertubex:innertubex:$innerTubeX")
    implementation("io.ktor:ktor-client-okhttp:$ktor")
    implementation("io.ktor:ktor-client-content-negotiation:$ktor")
    implementation("io.ktor:ktor-client-encoding:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
}
