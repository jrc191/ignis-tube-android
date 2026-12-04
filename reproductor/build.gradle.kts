import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firma de las versiones publicadas: datos en keystore.properties (fuera de git). Sin ese archivo, la release sale sin firmar.
val propsFirma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "dev.arranque.musica"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.arranque.musica"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-beta.1"
        // El movil es arm64: se omiten las librerias nativas de otras arquitecturas (FFmpeg pesa mucho).
        if (!project.hasProperty("abiTodas")) ndk { abiFilters += "arm64-v8a" }
        // APK de prueba (-Pprueba, lo compila GitHub Actions): se instala junto a la app de siempre sin tocar sus datos.
        if (project.hasProperty("prueba")) {
            applicationIdSuffix = ".prueba"
            versionNameSuffix = "-prueba"
        }
    }

    signingConfigs {
        if (propsFirma.containsKey("storeFile")) create("publicacion") {
            storeFile = rootProject.file(propsFirma.getProperty("storeFile"))
            storePassword = propsFirma.getProperty("storePassword")
            keyAlias = propsFirma.getProperty("keyAlias")
            keyPassword = propsFirma.getProperty("keyPassword")
        }
        // Clave fija del APK de prueba: así cada versión de prueba se instala encima de la anterior. No es secreta (como
        // la de depuración de Android) y solo firma `dev.arranque.musica.prueba`, nunca la app publicada.
        if (project.hasProperty("prueba")) create("prueba") {
            storeFile = file("prueba.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("prueba")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("publicacion")?.let { signingConfig = it }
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
    // Análisis de la biblioteca en segundo plano, solo mientras el móvil carga.
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    // Pruebas del dominio (Kotlin puro, en la JVM): se ejecutan en GitHub Actions con cada push.
    testImplementation("junit:junit:4.13.2")
}
