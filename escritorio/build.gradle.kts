import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Ignis Tube para Windows: Compose para escritorio, con el dominio de :nucleo y el YouTube Music de :enlinea. El sonido lo pone
// libmpv, que es nativo (scripts/libmpv.sh la descarga en recursos/windows).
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

// Lo que en la app del móvil no depende de Android se compila aquí tal cual, sin copiarlo: el cliente del contrato de red, las
// fuentes de letras, el formato de los ajustes de sonido y las fuentes.
val compartido = tasks.register<Sync>("compartido") {
    from("../enlinea/src/main/java")
    from("../reproductor/src/main/java") {
        include("dev/arranque/musica/tele/ClienteMovil.kt")
        include("dev/arranque/musica/data/LrcLib.kt", "dev/arranque/musica/data/NetEase.kt", "dev/arranque/musica/data/LetrasEnCadena.kt", "dev/arranque/musica/data/LecturaCompat.kt")
    }
    from("../motor/src/main/java") { include("dev/arranque/musica/data/AudioJson.kt") }
    into(layout.buildDirectory.dir("compartido"))
}
val fuentes = tasks.register<Sync>("fuentes") {
    from("../reproductor/src/main/res/font") { into("fuentes") }
    from("../docs/icono.svg")
    into(layout.buildDirectory.dir("fuentes"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    sourceSets["main"].kotlin.srcDir(compartido)
}
sourceSets["main"].resources.srcDir(fuentes)

// La misma versión que la app del móvil. La de prueba lleva además el número de la ejecución de la CI (-PcodigoVersion).
val delMovil = providers.fileContents(rootProject.layout.projectDirectory.file("reproductor/build.gradle.kts")).asText.get()
val versionApp = Regex("versionName = \"([^\"]+)\"").find(delMovil)!!.groupValues[1]
val codigoApp = Regex("versionCode = .*\\?: (\\d+)").find(delMovil)!!.groupValues[1].toInt()
val ejecucion = providers.gradleProperty("codigoVersion").orNull?.toIntOrNull() ?: 0
val dePrueba = providers.gradleProperty("prueba").isPresent

// Las mismas versiones que :enlinea.
val innerTubeX = "96a4731632ef132eee52c8bdfd028c2dd62e194a"
val ktor = "3.6.2"

dependencies {
    implementation(project(":nucleo"))
    implementation(compose.desktop.currentOs)   // con el Skia del sistema en que se compila
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("com.github.MetrolistGroup.innertubex:innertubex:$innerTubeX")
    implementation("io.ktor:ktor-client-okhttp:$ktor")
    implementation("io.ktor:ktor-client-content-negotiation:$ktor")
    implementation("io.ktor:ktor-client-encoding:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("org.xerial:sqlite-jdbc:3.50.3.0")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.json:json:20250517")
    implementation("org.slf4j:slf4j-nop:2.0.17")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // En Windows, la libmpv del instalador; en Linux, la del sistema. Sin ninguna, las pruebas del motor se saltan.
    systemProperty("jna.library.path", file("recursos/windows").path)
}

compose.desktop {
    application {
        mainClass = "dev.arranque.musica.escritorio.PrincipalKt"
        jvmArgs += listOf(
            "-Dignis.version=$versionApp", "-Dignis.ejecucion=${if (dePrueba) ejecucion else 0}",
            // Poca memoria: un recolector sin hilos propios, un montón que empieza pequeño y que devuelve lo que no usa.
            "-XX:+UseSerialGC", "-Xms24m", "-Xmx384m", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=25", "-Xss512k", "-XX:ReservedCodeCacheSize=96m",
            // Arranque: las clases ya leídas se guardan junto a la app la primera vez que se cierra.
            "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=\$APPDIR/ignis.jsa", "-Xlog:cds=off", "-Xlog:cds+dynamic=off",
            "--enable-native-access=ALL-UNNAMED",
        )
        buildTypes.release.proguard { isEnabled.set(false) }
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = if (dePrueba) "Ignis Tube Prueba" else "Ignis Tube"
            description = "YouTube Music y tu música local, sincronizado con el móvil"
            vendor = "José Ramos Contioso"
            copyright = "© 2026 José Ramos Contioso. GPL-3.0"
            licenseFile.set(rootProject.file("LICENSE"))
            // Solo los módulos de Java que se usan: la app no lleva el JDK entero.
            modules("java.desktop", "java.sql", "java.naming", "jdk.unsupported", "java.logging", "java.net.http", "jdk.crypto.ec")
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
