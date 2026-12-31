import java.util.Properties

// Ignis Tube TV: la misma app que la del móvil (mismo código, mismas pantallas y funciones, en horizontal) empaquetada
// para Google TV. Compila las fuentes y recursos de :reproductor con su propio manifiesto (lanzador de la tele, sin
// widgets ni mini controlador). La biblioteca sale del móvil emparejado (paquete dev.arranque.musica.tele), que se activa
// solo cuando el paquete es dev.arranque.tube.tele…
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val propsFirma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    // El mismo que :reproductor: el código compartido usa dev.arranque.musica.R.
    namespace = "dev.arranque.musica"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    sourceSets {
        getByName("main") {
            // Con el Kotlin integrado de AGP 9, el código Kotlin sale de `kotlin`, no de `java`: con java.srcDirs el APK
            // se quedaba sin ninguna clase de la app (y se cerraba al abrir). La CI comprueba que esté AppMusica.
            kotlin.srcDirs("../reproductor/src/main/java")
            res.srcDirs("../reproductor/src/main/res")
        }
    }

    defaultConfig {
        applicationId = "dev.arranque.tube.tele"
        minSdk = 26
        targetSdk = 35
        // La CI numera cada APK de prueba con su ejecución (-PcodigoVersion): así la app sabe si hay uno más nuevo.
        versionCode = (project.findProperty("codigoVersion") as String?)?.toIntOrNull() ?: 10001
        versionName = "0.1.0-beta.1"
        // Muchas teles (el Chromecast con Google TV, por ejemplo) tienen Android de 32 bits: van las dos de ARM. El APK de
        // prueba solo lleva la de 32 bits, que también funciona en las de 64 (se compila y empaqueta antes en la CI).
        // -PabiTodas añade las de x86 (emuladores).
        if (!project.hasProperty("abiTodas")) ndk {
            abiFilters += if (project.hasProperty("prueba")) listOf("armeabi-v7a") else listOf("arm64-v8a", "armeabi-v7a")
        }
        val prueba = project.hasProperty("prueba")
        manifestPlaceholders["nombreApp"] = if (prueba) "Tube TV Prueba" else "Ignis Tube TV"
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("reproductor/proguard-rules.pro"))
            (signingConfigs.findByName("publicacion") ?: signingConfigs.findByName("prueba"))?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Las mismas que :reproductor (el código es el mismo).
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("dev.chrisbanes.haze:haze-blur:2.2.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.2.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation(project(":motor"))
    implementation(project(":enlinea"))
    implementation("androidx.media3:media3-session:1.11.1")
    // Monta el vídeo de la tarjeta de compartir.
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("androidx.media3:media3-effect:1.11.1")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
}
