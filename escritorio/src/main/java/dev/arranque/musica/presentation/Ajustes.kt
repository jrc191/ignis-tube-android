package dev.arranque.musica.presentation

/**
 * Lo único que las fuentes de letras del móvil (que aquí se compilan tal cual, ver `compartido` en build.gradle.kts) preguntan a
 * los ajustes de la app.
 */
object Ajustes {
    @Volatile var letraNetease: Boolean = true
}
