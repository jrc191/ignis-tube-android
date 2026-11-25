plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.arranque.musica"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.arranque.musica"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        // El movil es arm64: se omiten las librerias nativas de otras arquitecturas (FFmpeg pesa mucho).
        if (!project.hasProperty("abiTodas")) ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Compose (interfaz), Media3 (motor y sesion multimedia) y decodificadores FFmpeg.
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    // Decodificadores FFmpeg para formatos que Android no abre (APE, WavPack, DSD, WMA...).
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.8.0-0.9.0")
}
