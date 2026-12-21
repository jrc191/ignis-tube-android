package dev.arranque.musica.domain

import java.io.IOException

/**
 * Cuándo y cómo se puede usar YouTube Music con la red que hay. La implementa la app (que sabe qué red hay y qué se
 * eligió en Ajustes) y la consultan el catálogo y el reproductor antes de cada petición.
 */
interface PoliticaRed {
    /** «Ahorro de datos»: audio de menos calidad, miniaturas pequeñas y nada pedido por adelantado. */
    val ahorro: Boolean
    /** Si ahora se puede pedir algo a YouTube Music. */
    fun permitida(): Boolean
    /**
     * Si ahora se pueden oír canciones de YouTube Music: permitido y con red. Si no, en las listas salen atenuadas y el
     * reproductor las salta (vuelven a sonar al volver la conexión).
     */
    fun disponible(): Boolean = permitida()
    /** Por qué no está disponible, para los avisos: «Sin conexión» o «Sin Wi-Fi». */
    val motivo: String get() = "Sin Wi-Fi"
}

/** La red tal como la ve el sistema: si hay conexión y si es de pago por uso (datos móviles, punto de acceso). */
data class EstadoRed(val conectada: Boolean, val dePago: Boolean)

/** YouTube Music no se puede usar con esta red («Solo con Wi-Fi» y la red es de pago por uso o no hay red). */
class RedNoPermitida : IOException(MENSAJE) {
    companion object {
        const val MENSAJE = "Sin Wi-Fi: «Solo con Wi-Fi» está activado y YouTube Music espera a que te conectes a una red Wi-Fi"
    }
}

/** Qué hacer con la canción de YouTube que suena cuando la red deja de estar permitida. */
enum class AlFallarRed { SALTAR, PAUSAR }

/** Las decisiones de la política de red, sin Android: así se prueban en la JVM. */
object ReglasRed {
    /** Lo que se guarda por delante mientras suena una canción de YouTube con «Ahorro de datos». */
    const val ADELANTO_AHORRO_MS = 20_000L
    /** A partir de aquí la canción ya había empezado a sonar: no se salta, se pausa. */
    const val YA_SONABA_MS = 1_000L

    private val tamanoMiniatura = Regex("=w\\d+-h\\d+")

    /** Con «Solo con Wi-Fi» hace falta red y que no sea de pago por uso; sin él, siempre (si no hay red, fallará sola). */
    fun permitida(soloWifi: Boolean, red: EstadoRed): Boolean = !soloWifi || (red.conectada && !red.dePago)

    /** Si se pueden oír canciones de YouTube Music: hay red y está permitida. */
    fun disponible(soloWifi: Boolean, red: EstadoRed): Boolean = red.conectada && permitida(soloWifi, red)

    /** Por qué no se pueden oír: sin red, «Sin conexión»; con red de pago y «Solo con Wi-Fi», «Sin Wi-Fi». */
    fun motivo(red: EstadoRed): String = if (!red.conectada) "Sin conexión" else "Sin Wi-Fi"

    /** Las miniaturas de YouTube Music llevan el tamaño en la URL («=w120-h120…»): pequeñas con ahorro, grandes sin él. */
    fun miniatura(url: String, ahorro: Boolean): String =
        url.replace(tamanoMiniatura, if (ahorro) "=w226-h226" else "=w544-h544")

    /** Al fallar la red: si la canción ya sonaba, se pausa donde está; si no había empezado, se salta. */
    fun alFallar(posicionMs: Long): AlFallarRed = if (posicionMs > YA_SONABA_MS) AlFallarRed.PAUSAR else AlFallarRed.SALTAR

    /** Si se puede oír esta canción ahora: las locales siempre; las de YouTube, solo con la red permitida. */
    fun puedeSonar(c: Cancion, permitida: Boolean): Boolean = permitida || c.origen == Origen.LOCAL

    /** Sin preescucha (transiciones, fragmentos) de canciones de YouTube con «Ahorro de datos». */
    fun preescuchaPermitida(ahorro: Boolean, canciones: List<Cancion>): Boolean =
        !ahorro || canciones.none { it.origen == Origen.YOUTUBE }

    /**
     * La primera canción que se puede oír tras `desde`, siguiendo el orden de la cola con `siguiente` (null = no hay
     * más). Da como mucho una vuelta: si repetir está activado y ninguna vale, null.
     */
    fun siguientePosible(desde: Int, siguiente: (Int) -> Int?, puede: (Int) -> Boolean): Int? {
        var i = siguiente(desde)
        val vistos = HashSet<Int>()
        while (i != null && vistos.add(i)) {
            if (i != desde && puede(i)) return i
            if (i == desde) return null
            i = siguiente(i)
        }
        return null
    }
}

/** Política con los interruptores de Ajustes y la red del sistema, leídos en cada consulta. */
class PoliticaRedAjustes(
    private val soloWifi: () -> Boolean,
    private val ahorroDatos: () -> Boolean,
    private val red: () -> EstadoRed,
) : PoliticaRed {
    override val ahorro: Boolean get() = ahorroDatos()
    override fun permitida(): Boolean = ReglasRed.permitida(soloWifi(), red())
    override fun disponible(): Boolean = ReglasRed.disponible(soloWifi(), red())
    override val motivo: String get() = ReglasRed.motivo(red())
}
