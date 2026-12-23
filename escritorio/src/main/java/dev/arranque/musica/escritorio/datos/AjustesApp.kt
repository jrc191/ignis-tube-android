package dev.arranque.musica.escritorio.datos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.PoliticaRed
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Los mismos tres estilos que en el móvil y en la tele. */
enum class Estilo(val etiqueta: String, val detalle: String) {
    ESCENA("Escena", "Negro, verde y portadas grandes"),
    MATERIAL("Material", "Material 3, con formas redondas"),
    CRISTAL("Cristal", "Vidrio sobre la portada de lo que suena"),
}

enum class Tema(val etiqueta: String) { OSCURO("Oscuro"), CLARO("Claro") }

/** Ajustes de la app. Cada uno se lee como una variable (Compose se entera de los cambios) y se guarda solo. */
class AjustesApp(private val b: Biblioteca) : PoliticaRed {
    private inner class Guardado<T>(private val clave: String, inicial: T, leer: (String) -> T?, private val escribir: (T) -> String) : ReadWriteProperty<Any?, T> {
        private var valor by mutableStateOf(b.ajuste(clave)?.let(leer) ?: inicial)
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = valor
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { valor = value; b.fijarAjuste(clave, escribir(value)) }
    }
    private fun si(clave: String, inicial: Boolean) = Guardado(clave, inicial, String::toBooleanStrictOrNull, Boolean::toString)
    private fun numero(clave: String, inicial: Int) = Guardado(clave, inicial, String::toIntOrNull, Int::toString)
    private inline fun <reified E : Enum<E>> uno(clave: String, inicial: E) = Guardado(clave, inicial, { v -> enumValues<E>().firstOrNull { it.name == v } }, { it.name })

    var estilo by uno("estilo", Estilo.ESCENA)
    var tema by uno("tema", Tema.OSCURO)
    /** Posición en la lista de acentos, o -1 para el propio del estilo. */
    var acento by numero("acento", -1)
    var animaciones by si("animaciones", true)
    var radio by si("radio", true)
    var ahorroDatos by si("ahorroDatos", false)
    /** MB de canciones de la red que se guardan para no volver a descargarlas; 0 = ninguna. */
    var cacheMb by numero("cacheMb", 1024)
    var video by si("video", true)
    var letraEnLinea by si("letraEnLinea", true)
    var letraNetease by si("letraNetease", true)
    var letraGrande by numero("letraTamano", 28)
    /** Al cerrar la ventana, la música sigue y la app se queda junto al reloj. */
    var cerrarABandeja by si("bandeja", true)
    var buscarVersiones by si("versiones", true)
    var riel by si("rielAbierto", true)

    override val ahorro: Boolean get() = ahorroDatos
    override fun permitida(): Boolean = true
    override val motivo: String get() = "Sin conexión"
}
