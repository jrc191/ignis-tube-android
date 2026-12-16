import java.util.Properties

// App de Google TV de Ignis Tube: se empareja con el móvil (contrato v1 de nucleo/red) y reproduce su biblioteca por la
// red de casa, y además busca y reproduce YouTube Music. Reutiliza el dominio, el motor y :enlinea; no depende de la
// app del móvil.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val propsFirma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "dev.arranque.musica.tele"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "dev.arranque.tube.tele"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-dev"
        // Muchas teles (el Chromecast con Google TV, por ejemplo) tienen Android de 32 bits: van las dos de ARM.
        // -PabiTodas añade las de x86 (emuladores).
        if (!project.hasProperty("abiTodas")) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // APK de prueba (-Pprueba): se instala junto a la de siempre, con nombre y colores propios.
        val prueba = project.hasProperty("prueba")
        manifestPlaceholders["nombreApp"] = if (prueba) "Tube TV Prueba" else "@string/app_name"
        manifestPlaceholders["iconoApp"] = if (prueba) "@mipmap/ic_launcher_prueba" else "@mipmap/ic_launcher"
        manifestPlaceholders["bannerApp"] = if (prueba) "@drawable/banner_prueba" else "@drawable/banner"
        if (prueba) {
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
        // La misma clave de prueba (no secreta) que el APK de prueba del móvil.
        if (project.hasProperty("prueba")) create("prueba") {
            storeFile = rootProject.file("reproductor/prueba.jks")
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            (signingConfigs.findByName("publicacion") ?: signingConfigs.findByName("prueba"))?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    // Dominio y motor compartidos con el móvil, y YouTube Music.
    implementation(project(":motor"))
    implementation(project(":enlinea"))
    // Sesión multimedia: el mando de la tele y el Asistente controlan la música.
    implementation("androidx.media3:media3-session:1.11.1")
}
