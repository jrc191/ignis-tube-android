import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Dominio de Ignis Música: modelos, casos de uso, análisis musical, orden para mezclar y transiciones.
// Kotlin puro, sin Android: lo comparten la app del móvil y la de la tele, y sus pruebas corren en la JVM.
plugins {
    id("org.jetbrains.kotlin.jvm")
    // JSON del contrato de red entre el móvil y la tele (paquete red).
    id("org.jetbrains.kotlin.plugin.serialization")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    // Solo los tipos de Flow que usan las interfaces de los repositorios.
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    testImplementation("junit:junit:4.13.2")
}
