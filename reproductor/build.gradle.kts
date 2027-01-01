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
    // 37.1: lo pide Compose 1.13 (BOM 2026.12). Solo afecta a la compilación, no a los móviles (targetSdk y minSdk aparte).
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Otra app distinta de Ignis Música: se instala junto a ella. El paquete del código (namespace) sigue siendo el de
        // Ignis para poder traer sus cambios con git merge sin conflictos.
        applicationId = "dev.arranque.tube"
        minSdk = 26
        targetSdk = 35
        // La CI numera cada APK de prueba con su ejecución (-PcodigoVersion): así la app sabe si hay uno más nuevo.
        versionCode = (project.findProperty("codigoVersion") as String?)?.toIntOrNull() ?: 10001
        versionName = "0.1.0-beta.1"
        // Para compilar rápido en local solo se empaqueta arm64 (FFmpeg pesa mucho). -PabiTodas mete las cuatro
        // arquitecturas en un solo APK y -PporAbi (lo usa la publicación) saca un APK por arquitectura más el universal.
        if (!project.hasProperty("abiTodas") && !project.hasProperty("porAbi")) ndk { abiFilters += "arm64-v8a" }
        // APK de prueba (-Pprueba, lo compila GitHub Actions): se instala junto a la app de siempre sin tocar sus datos.
        // Nombre e icono propios para no confundirla con la de siempre en el cajón de apps (ver AndroidManifest.xml).
        val prueba = project.hasProperty("prueba")
        manifestPlaceholders["nombreApp"] = if (prueba) "Tube Prueba" else "@string/app_name"
        manifestPlaceholders["iconoApp"] = if (prueba) "@mipmap/ic_launcher_prueba" else "@mipmap/ic_launcher"
        manifestPlaceholders["widgetBarra"] = if (prueba) "Tube Prueba · barra" else "Ignis Tube · barra"
        manifestPlaceholders["widgetLinea"] = if (prueba) "Tube Prueba · tira" else "Ignis Tube · tira"
        manifestPlaceholders["widgetGrande"] = if (prueba) "Tube Prueba · grande" else "Ignis Tube · grande"
        if (prueba) {
            applicationIdSuffix = ".prueba"
            versionNameSuffix = "-prueba"
        }
    }

    // Un APK por arquitectura (cada uno lleva solo su FFmpeg) y uno universal con todas. Mismo versionCode en todos:
    // se instalan desde GitHub, no desde Play, y así cualquiera se actualiza encima de otro.
    if (project.hasProperty("porAbi")) splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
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
        // la de depuración de Android) y solo firma `dev.arranque.tube.prueba`, nunca la app publicada.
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
            // R8 reduce y optimiza el código (con él Compose va bastante más fluido) y quita los recursos sin usar.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Con -Pprueba (GitHub Actions) se firma con la clave de prueba: así también hay APK de prueba optimizado.
            (signingConfigs.findByName("publicacion") ?: signingConfigs.findByName("prueba"))?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Compose (interfaz), Media3 (motor y sesion multimedia) y decodificadores FFmpeg.
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    // Vidrio desenfocado del estilo Cristal (barra de pestañas y botones flotantes): desenfoca lo que hay detrás.
    implementation("dev.chrisbanes.haze:haze-blur:2.3.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.2.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")
    // Dominio y motor compartidos con la app de la tele.
    implementation(project(":motor"))
    // YouTube Music (InnerTubeX).
    implementation(project(":enlinea"))
    implementation("androidx.media3:media3-session:1.11.1")
    // Monta el vídeo de la tarjeta de compartir.
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("androidx.media3:media3-effect:1.11.1")
    // Servidor HTTP pequeño para compartir la biblioteca con la tele en la red de casa.
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    // Análisis de la biblioteca en segundo plano, solo mientras el móvil carga.
    implementation("androidx.work:work-runtime-ktx:2.12.0")
}
