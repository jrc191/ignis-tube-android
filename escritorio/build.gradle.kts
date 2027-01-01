import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Ignis Tube para PC (Windows y Linux): Compose para escritorio, con el dominio de :nucleo y el YouTube Music de :enlinea. El sonido lo pone
// libmpv, que es nativo (scripts/libmpv.sh la descarga en recursos/windows; scripts/libmpv-linux.sh la compila en recursos/linux).
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

// La interfaz, los ajustes y los datos son los de la app del móvil: se compila su código tal cual, sin copiarlo, sobre una capa que
// sustituye a Android (src/android). Solo se deja fuera lo que no existe en un PC (servicios, widgets, notificaciones, el servidor
// del móvil) o se hace de otra forma: eso está en src/main con el mismo nombre.
val compartido = tasks.register<Sync>("compartido") {
    from("../enlinea/src/main/java")
    from("../motor/src/main/java") { include("dev/arranque/musica/data/AudioJson.kt", "dev/arranque/musica/data/ColaEnDisco.kt") }
    from("../reproductor/src/main/java") {
        val m = "dev/arranque/musica"
        exclude("$m/widget/**", "$m/overlay/**", "$m/player/**")
        exclude("$m/presentation/AppMusica.kt", "$m/presentation/MusicaActivity.kt", "$m/presentation/PreviewRecap.kt")
        exclude("$m/compartir/Servi*.kt", "$m/compartir/RutasCentro.kt", "$m/compartir/SesionPropia.kt", "$m/compartir/VideoTarjeta.kt", "$m/compartir/CapaLetra.kt", "$m/compartir/EnviarCancion.kt", "$m/compartir/AlmacenCopias.kt")
        exclude("$m/data/DecodificadorAudio.kt", "$m/data/EscanerSaf.kt", "$m/data/EtiquetasAudio.kt", "$m/data/EtiquetasAiff.kt", "$m/data/Id3Anio.kt")
        exclude("$m/escena/VideoFondo.kt", "$m/escena/VideoAlCompas.kt", "$m/intro/SonidoIntro.kt")
        exclude("$m/tele/BuscadorMoviles.kt", "$m/tele/Dictado.kt", "$m/tele/InformeFallo.kt", "$m/tele/MandoTele.kt", "$m/tele/ServidorRelevo.kt")
    }
    into(layout.buildDirectory.dir("compartido"))
}
val fuentes = tasks.register<Sync>("fuentes") {
    from("../reproductor/src/main/res/font") { into("fuentes") }
    from("../reproductor/src/main/res/raw") { into("sonidos") }
    from("../docs/icono.svg")
    into(layout.buildDirectory.dir("fuentes"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    sourceSets["main"].kotlin.srcDir(compartido)
    sourceSets["main"].kotlin.srcDir("src/android/kotlin")
}
sourceSets["main"].resources.srcDir(fuentes)

// La misma versión que la app del móvil. La de prueba lleva además el número de la ejecución de la CI (-PcodigoVersion).
val delMovil = providers.fileContents(rootProject.layout.projectDirectory.file("reproductor/build.gradle.kts")).asText.get()
val versionApp = Regex("versionName = \"([^\"]+)\"").find(delMovil)!!.groupValues[1]
val codigoApp = Regex("versionCode = .*\\?: (\\d+)").find(delMovil)!!.groupValues[1].toInt()
val ejecucion = providers.gradleProperty("codigoVersion").orNull?.toIntOrNull() ?: 0
val dePrueba = providers.gradleProperty("prueba").isPresent
val enLinux = System.getProperty("os.name") == "Linux"
/** El nombre del programa y de su carpeta. En Linux, sin espacios ni mayúsculas, como es costumbre. */
val programa = if (enLinux) (if (dePrueba) "ignis-tube-prueba" else "ignis-tube") else if (dePrueba) "Ignis Tube Prueba" else "Ignis Tube"

// Las mismas versiones que :enlinea.
val innerTubeX = "96a4731632ef132eee52c8bdfd028c2dd62e194a"
val ktor = "3.6.3"

dependencies {
    implementation(project(":nucleo"))
    implementation(compose.desktop.currentOs)   // con el Skia del sistema en que se compila
    implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")   // con las formas expresivas, como en el móvil
    // Lo mismo que usa la app del móvil, en su versión para escritorio.
    implementation("dev.chrisbanes.haze:haze-blur:2.3.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.2.0")
    implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("com.github.MetrolistGroup.innertubex:innertubex:$innerTubeX")
    implementation("io.ktor:ktor-client-okhttp:$ktor")
    implementation("io.ktor:ktor-client-content-negotiation:$ktor")
    implementation("io.ktor:ktor-client-encoding:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
    implementation("net.java.dev.jna:jna:5.19.1")
    // En Linux, para hablar con el escritorio: teclas multimedia, notificaciones y selector de archivos.
    implementation("com.github.hypfvieh:dbus-java-core:5.2.2")
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.2.2")
    implementation("org.xerial:sqlite-jdbc:3.50.3.0")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.json:json:20250517")
    implementation("org.slf4j:slf4j-nop:2.0.17")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // La libmpv del instalador o, si no está, la del sistema. Sin ninguna, las pruebas del motor se saltan.
    systemProperty("jna.library.path", file(if (enLinux) "recursos/linux" else "recursos/windows").path)
}

compose.desktop {
    application {
        mainClass = "dev.arranque.musica.escritorio.PrincipalKt"
        jvmArgs += listOf(
            "-Dignis.version=$versionApp", "-Dignis.ejecucion=${if (dePrueba) ejecucion else 0}",
            // Poca memoria: un recolector sin hilos propios, un montón que empieza pequeño y que devuelve lo que no usa.
            "-XX:+UseSerialGC", "-Xms64m", "-Xmn24m", "-Xmx512m", "-XX:MinHeapFreeRatio=15", "-XX:MaxHeapFreeRatio=35", "-Xss512k", "-XX:ReservedCodeCacheSize=96m",
            // Arranque: las clases ya leídas se guardan junto a la app la primera vez que se cierra.
            "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=\$APPDIR/ignis.jsa", "-Xlog:cds=off", "-Xlog:cds+dynamic=off",
            "--enable-native-access=ALL-UNNAMED",
        )
        // Para que la ventana lleve el nombre de su entrada del menú.
        if (enLinux) jvmArgs += "--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED"
        buildTypes.release.proguard { isEnabled.set(false) }
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = programa
            description = "YouTube Music y tu música local, sincronizado con el móvil"
            vendor = "José Ramos Contioso"
            copyright = "© 2026 José Ramos Contioso. GPL-3.0"
            licenseFile.set(rootProject.file("LICENSE"))
            // Solo los módulos de Java que se usan: la app no lleva el JDK entero.
            modules("java.desktop", "java.sql", "java.naming", "jdk.unsupported", "java.logging", "java.net.http", "jdk.crypto.ec")
            if (enLinux) modules("jdk.security.auth")   // para identificarse en D-Bus
            appResourcesRootDir.set(layout.projectDirectory.dir("recursos"))
            windows {
                // El instalador solo admite tres números y no instala encima de otra con los mismos: el último lleva el parche y la
                // beta (como versionCode) o, en las de prueba, la ejecución.
                packageVersion = versionApp.split('.', '-').let { v -> "${v[0]}.${v[1]}.${if (dePrueba) ejecucion else codigoApp % 10_000}" }
                iconFile.set(project.file("icono.ico"))
                perUserInstall = true
                menu = true
                shortcut = true
                menuGroup = "Ignis Tube"
                // Fijo: así una versión nueva sustituye a la anterior.
                upgradeUuid = if (dePrueba) "5d6f0a1c-2f0b-4c52-9f0e-8a4f0d6f7b12" else "b8a6c9d2-5c64-4b7d-9a55-1f3f2f6b0e41"
            }
        }
    }
}

/**
 * El Java que va en el instalador no trae el archivo con las clases del propio Java ya leídas (`classes.jsa`), y sin él tampoco se
 * guarda el de la app: cada arranque leía y comprobaba miles de clases una a una. Se crea aquí, con un `java` prestado del JDK.
 */
tasks.matching { it.name == "createRuntimeImage" }.configureEach {
    doLast {
        val imagen = outputs.files.files.first { File(it, "lib/modules").isFile }
        val exe = if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java"
        val jdk = File(System.getProperty("java.home"))
        val java = File(imagen, "bin/$exe")
        val prestado = !java.exists()
        if (prestado) { java.parentFile.mkdirs(); File(jdk, "bin/$exe").copyTo(java); java.setExecutable(true) }
        val salida = ProcessBuilder(java.path, "-XX:+UseSerialGC", "-Xshare:dump").redirectErrorStream(true).start()
        val texto = salida.inputStream.bufferedReader().readText()
        check(salida.waitFor() == 0 && imagen.walk().any { it.name == "classes.jsa" }) { "No se ha creado classes.jsa: ${texto.takeLast(2_000)}" }
        if (prestado) java.delete()
    }
}

/**
 * El paquete para Linux: la app con su Java, su libmpv y el guion que la pone en el menú, en una carpeta que vale en cualquier
 * distribución y no necesita permisos de administrador (en Bazzite y las demás inmutables, el sistema no se toca).
 */
if (enLinux) tasks.register<Tar>("paqueteLinux") {
    dependsOn("createDistributable")
    val app = layout.buildDirectory.dir("compose/binaries/main/app/$programa")
    from(app) { exclude("lib/app/ignis.jsa") }
    from("linux/instalar.sh")
    from("linux/icono-symbolic.svg") { rename("icono-symbolic.svg", "$programa-symbolic.svg") }
    from("../docs/icono.svg")
    into(programa)
    archiveFileName.set(if (dePrueba) "IgnisTube-linux-prueba-$ejecucion.tar.gz" else "IgnisTube-v$versionApp-linux.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("linux"))
    compression = Compression.GZIP
    // De serie, Gradle pone a todos los mismos permisos y fecha: el programa no se podría ejecutar y su archivo de clases no valdría.
    useFileSystemPermissions()
    isPreserveFileTimestamps = true
}
