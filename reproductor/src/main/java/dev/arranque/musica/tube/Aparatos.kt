package dev.arranque.musica.tube

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.red.AparatoRed
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.EnlaceSesion
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.red.SesionVista
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ignis Tube: la sesión vista desde esta app, sea la del móvil (que la lleva: `compartir/SesionMovil`) o la de la tele (que la sigue
 * por la red: `tele/MandoTele`). De aquí la leen el reproductor y las pantallas.
 */
object Aparatos : EnlaceSesion {
    /** Cómo se llega a los demás aparatos. */
    interface Via {
        val yo: String
        fun ordenar(para: String, orden: OrdenRed)
        /** Pasa lo que suena al aparato `a`. false si allí no se puede oír o no se ha podido avisar. */
        suspend fun pasar(a: String): Boolean
        /** Una canción de otro aparato que no está en la biblioteca de este. */
        fun ver(c: CancionMando): Cancion? = c.aDominio(null)
    }

    private val _vista = MutableStateFlow<SesionVista?>(null)
    override val vista: StateFlow<SesionVista?> = _vista.asStateFlow()
    @Volatile private var via: Via? = null
    /** La biblioteca de este aparato por id: la mantiene al día `ContenedorMusica`. */
    @Volatile var biblioteca: Map<String, Cancion> = emptyMap()

    override val yo: String get() = via?.yo.orEmpty()

    fun publicar(v: Via, s: SesionRed) { via = v; _vista.value = SesionVista(s, System.currentTimeMillis()) }
    fun desconectar() { _vista.value = null }

    override fun ordenar(para: String, orden: OrdenRed) { via?.ordenar(para, orden) }
    suspend fun pasar(a: String): Boolean = via?.pasar(a) == true

    override fun ver(c: CancionMando): Cancion =
        (if (c.videoId == null) biblioteca[c.id] else null) ?: via?.ver(c)
            // Un archivo que solo está en el otro aparato: se ve su nombre, sin portada.
            ?: Cancion(c.id, "remota:${c.id}", c.titulo, c.artista, c.album, c.duracionMs, 0, "", "", null)

    /** El otro aparato en el que se está escuchando, o null si es este (o ninguno). */
    fun otro(s: SesionVista? = _vista.value): AparatoRed? = s?.sesion?.let { if (it.activo == null || it.activo == yo) null else it.de(it.activo) }
    /** Los demás aparatos conectados. */
    fun demas(s: SesionVista?): List<AparatoRed> = s?.sesion?.aparatos.orEmpty().filter { it.id != yo }
}

/** El icono de un aparato de la sesión. */
internal fun iconoAparato(aparato: String) = when (aparato) {
    EstadoTeleRed.APARATO_PC -> IconosTube.Pc
    EstadoTeleRed.APARATO_TELE -> IconosTube.Tele
    else -> IconosTube.Movil
}
