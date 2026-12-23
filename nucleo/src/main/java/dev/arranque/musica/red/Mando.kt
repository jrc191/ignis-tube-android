package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.cancionEnLinea
import kotlinx.serialization.Serializable

/**
 * El móvil controla lo que suena en la tele (como «Conectar a un dispositivo»). Va por el canal que ya existe: la tele
 * pregunta al móvil por órdenes (esperando hasta que haya alguna) y le cuenta qué suena. Las dos rutas piden el token de
 * emparejamiento, como el resto. Es una ampliación del contrato v1: quien no la conozca, no la usa.
 */
object RutasMando {
    /** `GET ?tele=<id>&desde=<seq>&espera=<ms>`: las órdenes posteriores a `desde`, esperando como mucho `espera`. */
    const val MANDO = "/v1/mando"
    /** `POST` con [EstadoTeleRed]: lo que suena en la tele. */
    const val ESTADO_TELE = "/v1/tele/estado"
}

/**
 * Qué se le pide al otro aparato (la tele, el PC o el móvil). Las de la segunda línea llegaron con la app de Windows: quien
 * no las conozca las ignora.
 */
enum class TipoOrden {
    REPRODUCIR, ALTERNAR, PAUSAR, SIGUIENTE, ANTERIOR, BUSCAR,
    SALTAR, QUITAR, MOVER, ANADIR, LIMPIAR, ALEATORIO, REPETIR, VOLUMEN,
}

/**
 * Una canción mandada a la tele: si es de YouTube Music, su `videoId` (la tele la pide a YouTube); si no, es del móvil y
 * la tele la pide al móvil por su id.
 */
@Serializable
data class CancionMando(
    val id: String,
    val titulo: String,
    val artista: String,
    val album: String = "",
    val duracionMs: Long = 0,
    val videoId: String? = null,
) {
    /** La canción en la tele: de YouTube, o del móvil (su audio en `base`). */
    fun aDominio(base: String?): Cancion? {
        videoId?.let { v ->
            if (UriEnLinea.videoId(UriEnLinea.ESQUEMA + v) == null) return null
            return cancionEnLinea(v, titulo, listOf(artista), album, duracionMs)
        }
        val b = base ?: return null
        return CancionRed(id, titulo, artista, album, duracionMs, 0, "").aDominio(b)
    }

    companion object {
        fun de(c: Cancion) = CancionMando(c.id, c.titulo, c.artista, c.album, c.duracionMs, UriEnLinea.videoId(c.uri))
    }
}

/** Una orden con su número (crece siempre): la tele recuerda el último que ejecutó. */
@Serializable
data class OrdenRed(
    val seq: Long,
    val tipo: String,
    val canciones: List<CancionMando> = emptyList(),
    val indice: Int = 0,
    val ms: Long = 0,
    /** MOVER: a dónde va. ANADIR: 0 = al final, 1 = detrás de la que suena. ALEATORIO: 0 o 1. VOLUMEN: de 0 a 100. */
    val valor: Int = 0,
    /**
     * La canción a la que apunta `indice` (SALTAR, QUITAR, MOVER): si la cola cambió mientras llegaba la orden, se busca por
     * ella en vez de tocar otra.
     */
    val cancionId: String? = null,
    /** REPETIR: el nombre de [dev.arranque.musica.domain.Repetir]. */
    val texto: String? = null,
) {
    val tipoOrden: TipoOrden? get() = TipoOrden.entries.firstOrNull { it.name == tipo }
}

/** Respuesta a la tele: las órdenes nuevas y el número de la última que hay (para seguir desde ahí). */
@Serializable
data class MandoRed(val ordenes: List<OrdenRed>, val ultima: Long)

/** Lo que suena en una tele. `tele` es su id (estable); `nombre`, el que se enseña en el móvil. */
@Serializable
data class EstadoTeleRed(
    val tele: String,
    val nombre: String,
    val cancion: CancionMando? = null,
    val reproduciendo: Boolean = false,
    val posicionMs: Long = 0,
    val duracionMs: Long = 0,
    /** Para enseñar la portada en el móvil: la uri de la canción en la tele (yt://… o la del móvil). */
    val uri: String? = null,
    /**
     * Su cola alrededor de lo que suena ([ColaTele.trozo]), para seguirla en el móvil. Solo va cuando cambió (o de vez en
     * cuando); null = la misma que la última vez, la de [firmaCola]. [indiceCola] es la que suena dentro del trozo.
     */
    val cola: List<CancionMando>? = null,
    val indiceCola: Int = -1,
    val firmaCola: Int = 0,
    /** Posición en su cola de la primera canción del trozo: con ella se le puede pedir que salte, quite o mueva. */
    val desdeCola: Int = 0,
    val aleatorio: Boolean = false,
    val repetir: String = "NO",
    /** De 0 a 100, o null si no deja cambiarlo desde fuera. */
    val volumen: Int? = null,
    /** Qué es: «tele», «pc» o «movil». */
    val aparato: String = APARATO_TELE,
    /** Al estrenar sesión (ha cambiado quién la lleva): en la de antes se estaba escuchando en este. */
    val activo: Boolean = false,
    /** La tele se ofrece a llevar la sesión cuando falte el móvil (sin `host`: lo pone el móvil, que ve de dónde viene). */
    val relevo: RelevoRed? = null,
) {
    companion object {
        const val APARATO_TELE = "tele"
        const val APARATO_PC = "pc"
        const val APARATO_MOVIL = "movil"
    }
}

/** La cola de la tele que se cuenta al móvil: no entera (puede ser muy larga), sino lo que rodea a la que suena. */
object ColaTele {
    /** Las que van antes de la que suena (por si se vuelve atrás) y las que van después. */
    const val ANTES = 20
    const val DESPUES = 300
    /** Cada cuánto se manda aunque no cambie: el móvil pudo reiniciarse y perderla. */
    const val REPETIR_MS = 30_000L

    /** El trozo de `cola` alrededor de `indice` y dónde queda `indice` dentro de él; vacío si no suena nada. */
    fun <T> trozo(cola: List<T>, indice: Int): Pair<List<T>, Int> {
        if (indice !in cola.indices) return emptyList<T>() to -1
        val desde = (indice - ANTES).coerceAtLeast(0)
        val hasta = (indice + DESPUES + 1).coerceAtMost(cola.size)
        return cola.subList(desde, hasta).toList() to indice - desde
    }

    /** Lo que identifica un trozo: si no cambia, no hace falta volver a mandarlo. */
    fun firma(trozo: List<CancionMando>): Int = trozo.map { it.id }.hashCode()
}

/** Órdenes pendientes de una tele, numeradas. Guarda solo las últimas: una tele que se pierde muchas no las necesita. */
class ColaOrdenes(private val max: Int = 50, primera: Long = 0L) {
    private val ordenes = ArrayDeque<OrdenRed>()
    private var seq = primera

    @Synchronized
    fun poner(tipo: TipoOrden, canciones: List<CancionMando> = emptyList(), indice: Int = 0, ms: Long = 0): OrdenRed =
        poner(OrdenRed(0, tipo.name, canciones, indice, ms))

    /** La orden tal cual, con el número que le toca. */
    @Synchronized
    fun poner(orden: OrdenRed): OrdenRed {
        val o = orden.copy(seq = ++seq)
        ordenes.addLast(o)
        while (ordenes.size > max) ordenes.removeFirst()
        return o
    }

    /**
     * Las posteriores a `desde`. Con `desde` negativo (la tele acaba de arrancar) ninguna, solo el número de la última:
     * así no repite órdenes viejas al abrirse.
     */
    @Synchronized
    fun respuesta(desde: Long): MandoRed =
        if (desde < 0) MandoRed(emptyList(), seq) else MandoRed(ordenes.filter { it.seq > desde }, seq)
}

/** Si una tele sigue conectada: avisó de su estado hace poco. */
fun teleViva(ultimoAvisoMs: Long, ahoraMs: Long, margenMs: Long = 12_000): Boolean = ahoraMs - ultimoAvisoMs in 0..margenMs
