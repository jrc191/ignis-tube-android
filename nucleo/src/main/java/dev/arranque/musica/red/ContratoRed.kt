package dev.arranque.musica.red

import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Camelot
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Carril
import dev.arranque.musica.domain.CarrilMezcla
import dev.arranque.musica.domain.Curva
import dev.arranque.musica.domain.CurvasMezcla
import dev.arranque.musica.domain.PresetCarril
import dev.arranque.musica.domain.PuntoCurva
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.LineaLetra
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Transicion
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Contrato de red v1 entre el móvil (servidor) y la tele (cliente), en la red de casa. Lo comparten las dos apps:
 * cambiarlo es cambiar las dos. Nunca viajan rutas de archivos del móvil: solo ids y lo que se ve en pantalla.
 */
object ContratoRed {
    const val VERSION = 1
    /** Tipo de servicio NSD (mDNS) con el que se anuncia el móvil. */
    const val TIPO_SERVICIO = "_ignismusica._tcp"
    /** Puerto que se intenta primero; si está ocupado se usa otro y se anuncia por NSD. */
    const val PUERTO_PREFERIDO = 47321
    /** Claves TXT del anuncio NSD. */
    const val TXT_VERSION = "v"
    const val TXT_ID = "id"
    const val TXT_NOMBRE = "nombre"
    /** Cabecera de autenticación: `Authorization: Bearer <token>`. */
    const val CABECERA_AUTH = "Authorization"

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Rutas. Todas salvo INFO y EMPAREJAR piden token. */
    object Rutas {
        const val INFO = "/v1/info"
        const val EMPAREJAR = "/v1/emparejar"
        /** `?desde=<rev>`: si la biblioteca no cambió, responde `sinCambios` sin la lista. */
        const val CANCIONES = "/v1/canciones"
        const val LISTAS = "/v1/listas"
        const val TRANSICIONES = "/v1/transiciones"
        const val VERSIONES = "/v1/versiones"
        /** `?q=<frase>`: canciones del móvil cuya letra la lleva ([LetraHalladaRed]). */
        const val LETRAS = "/v1/letras"
        fun lista(id: Long) = "/v1/listas/$id"
        /** JPEG de la portada incrustada, reducida a `lado` píxeles. */
        fun portada(cancionId: String, lado: Int = 512) = "/v1/portada/$cancionId?lado=$lado"
        /** El archivo original, sin recodificar. Admite `Range`. */
        fun audio(cancionId: String) = "/v1/audio/$cancionId"
        fun letra(cancionId: String) = "/v1/letra/$cancionId"
        fun analisis(cancionId: String) = "/v1/analisis/$cancionId"
    }
}

@Serializable
data class InfoServidor(val nombre: String, val id: String, val version: Int, val canciones: Int, val rev: String)

@Serializable
data class PeticionEmparejar(val codigo: String, val nombreDispositivo: String)

@Serializable
data class RespuestaEmparejar(val token: String)

@Serializable
data class ErrorRed(val error: String)

/** Una canción tal como la ve la tele: sin ruta del archivo ni carpeta. */
@Serializable
data class CancionRed(
    val id: String,
    val titulo: String,
    val artista: String,
    val album: String,
    val duracionMs: Long,
    val pista: Int,
    val formato: String,
    val anadida: Long = 0,
    val anio: Int = 0,
    val genero: String = "",
    /** Lo que ocupa su archivo; 0 si no se sabe. */
    val bytes: Long = 0,
) {
    /** Canción del dominio cuyo `uri` es la ruta del audio en `base` (p. ej. `http://192.168.1.20:47321`). */
    fun aDominio(base: String) = Cancion(
        id = id, uri = base.trimEnd('/') + ContratoRed.Rutas.audio(id), titulo = titulo, artista = artista, album = album,
        duracionMs = duracionMs, pista = pista, formato = formato, carpeta = "", lrcUri = null, anadida = anadida, anio = anio, genero = genero,
    )

    companion object {
        fun de(c: Cancion) = CancionRed(c.id, c.titulo, c.artista, c.album, c.duracionMs, c.pista, c.formato, c.anadida, c.anio, c.genero)
    }
}

/** La biblioteca entera, o solo `sinCambios = true` si la tele ya tiene la revisión `rev`. */
@Serializable
data class BibliotecaRed(val rev: String, val sinCambios: Boolean = false, val canciones: List<CancionRed> = emptyList())

/** Una lista de reproducción. La foto propia no viaja en v1: la tele usa la portada de `portadaCancionId`. */
@Serializable
data class ListaRed(val id: Long, val nombre: String, val canciones: Int, val duracionMs: Long, val descripcion: String = "", val portadaCancionId: String? = null) {
    companion object {
        fun de(l: ListaReproduccion) = ListaRed(l.id, l.nombre, l.canciones, l.duracionMs, l.descripcion, l.portadaCancionId)
    }
}

/** Una lista con los ids de sus canciones, en orden. */
@Serializable
data class ListaConCanciones(
    val lista: ListaRed, val canciones: List<String>,
    /** Las de YouTube Music de la lista, con sus datos: no van en la biblioteca, así que solo con el id no se sabría cuáles son. */
    val deYouTube: List<CancionMando> = emptyList(),
)

@Serializable
data class LineaRed(val ms: Long, val texto: String)

@Serializable
data class LetraRed(val sincronizada: Boolean, val lineas: List<LineaRed>) {
    fun aDominio() = Letra(lineas.map { LineaLetra(it.ms, it.texto) }, sincronizada)

    companion object {
        fun de(l: Letra) = LetraRed(l.sincronizada, l.lineas.map { LineaRed(it.ms, it.texto) })
    }
}

@Serializable
data class AnalisisRed(
    val finSonidoMs: Long? = null, val bpm: Float? = null, val camelot: String? = null,
    /** Intro, outro y compases (para cuadrar las mezclas al ritmo). Una tele que no los conozca los ignora. */
    val introFinMs: Long? = null, val outroInicioMs: Long? = null, val compasInicioMs: Long? = null, val compasFinMs: Long? = null,
) {
    fun aDominio() = AnalisisCancion(finSonidoMs, bpm, Camelot.leer(camelot), introFinMs, outroInicioMs, compasInicioMs, compasFinMs)

    companion object {
        fun de(a: AnalisisCancion) = AnalisisRed(a.finSonidoMs, a.bpm, a.camelot?.toString(), a.introFinMs, a.outroInicioMs, a.compasInicioMs, a.compasFinMs)
    }
}

/** Archivo elegido a mano para una canción de YouTube Music (`enLinea`, su id); `cancion` null = siempre la de YouTube. */
@Serializable
data class VersionRed(val enLinea: String, val cancion: String? = null)

/** Una canción encontrada por su letra: el verso y cuándo se canta (null si no tiene tiempos). */
@Serializable
data class LetraHalladaRed(val id: String, val verso: String, val ms: Long? = null)

/** Transición elegida de la canción `de` a la canción `a`. */
@Serializable
data class TransicionRed(
    val de: String, val a: String, val estilo: String, val segundos: Int,
    /** Puntos elegidos en el editor de mezcla (null = automáticos). Una tele que no los conozca los ignora. */
    val salidaMs: Long? = null, val entradaMs: Long? = null,
    /** Duración exacta (cuadrada en compases) y curvas de cada carril; null = las del estilo. */
    val duracionMs: Long? = null, val curvas: CurvasRed? = null,
) {
    /** null si el estilo no se conoce (una versión más nueva del móvil): la tele usa entonces la automática. */
    fun aDominio(): Transicion? = EstiloTransicion.entries.firstOrNull { it.name == estilo }
        ?.let { Transicion(it, segundos, salidaMs, entradaMs, duracionMs, curvas?.aDominio()) }

    companion object {
        fun de(deId: String, aId: String, t: Transicion) =
            TransicionRed(deId, aId, t.estilo.name, t.segundos, t.salidaMs, t.entradaMs, t.duracionMs, t.curvas?.let(CurvasRed::de))
    }
}

/** Un punto de una curva de la mezcla. */
@Serializable
data class PuntoRed(val t: Float, val v: Float)

/** Un carril de la mezcla: `preset` es el nombre de [PresetCarril] (null = personalizado). */
@Serializable
data class CarrilRed(val preset: String? = null, val sale: List<PuntoRed>, val entra: List<PuntoRed>) {
    fun aDominio(carril: Carril): CarrilMezcla {
        val p = PresetCarril.entries.firstOrNull { it.name == preset && it.carril == carril }
        return CarrilMezcla(carril, p, Curva.ordenar(sale.map { PuntoCurva(it.t, it.v) }), Curva.ordenar(entra.map { PuntoCurva(it.t, it.v) }))
    }

    companion object {
        fun de(c: CarrilMezcla) = CarrilRed(c.preset?.name, c.sale.map { PuntoRed(it.t, it.v) }, c.entra.map { PuntoRed(it.t, it.v) })
    }
}

/** Las curvas de una mezcla. También es como se guardan en la base de datos del móvil. */
@Serializable
data class CurvasRed(val volumen: CarrilRed, val graves: CarrilRed, val filtro: CarrilRed) {
    fun aDominio() = CurvasMezcla(volumen.aDominio(Carril.VOLUMEN), graves.aDominio(Carril.GRAVES), filtro.aDominio(Carril.FILTRO))

    companion object {
        fun de(c: CurvasMezcla) = CurvasRed(CarrilRed.de(c.volumen), CarrilRed.de(c.graves), CarrilRed.de(c.filtro))
        fun leer(json: String?): CurvasMezcla? = try {
            json?.let { ContratoRed.json.decodeFromString(serializer(), it).aDominio() }
        } catch (_: Exception) {
            null
        }
        fun escribir(c: CurvasMezcla?): String? = c?.let { ContratoRed.json.encodeToString(serializer(), de(it)) }
    }
}
