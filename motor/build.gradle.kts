// Motor de reproducción de Ignis Música: ExoPlayer con fundido cruzado, ecualizador, ReplayGain y FFmpeg.
// No sabe nada de pantallas ni widgets: la app le engancha lo suyo con MotorMusica.integraciones.
plugins {
    id("com.android.library")
}

android {
    namespace = "dev.arranque.musica.motor"
    // 37.1: lo pide Compose 1.13 (BOM 2026.12). Solo afecta a la compilación, no a los móviles (targetSdk y minSdk aparte).
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":nucleo"))
    // La app usa el ExoPlayer del motor para su sesión multimedia y sus widgets.
    api("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.core:core-ktx:1.17.0")
    // Decodificadores FFmpeg para formatos que Android no abre (APE, WavPack, DSD, WMA...).
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.11.1-0.19.0")
}
