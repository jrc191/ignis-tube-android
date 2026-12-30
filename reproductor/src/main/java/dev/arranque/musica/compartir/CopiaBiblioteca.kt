package dev.arranque.musica.compartir

import android.content.Context
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.Copias
import dev.arranque.musica.tele.ClienteMovil
import dev.arranque.musica.tele.ErrorMovil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import kotlin.coroutines.coroutineContext

/** Cómo va la copia: `hechas` de `total` canciones (0 = nada que copiar) y, si se paró, por qué. `alDia`: está todo en los dos. */
data class EstadoCopia(val copiando: Boolean = false, val hechas: Int = 0, val total: Int = 0, val bytes: Long = 0, val bytesTotal: Long = 0, val cancion: String? = null, val falladas: Int = 0, val alDia: Boolean = false, val error: String? = null)

/**
 * «Las mismas canciones en los dos» (Ajustes → Tu móvil, en el PC): baja del móvil las que faltan aquí y le sube las de aquí que le
 * faltan a él ([Copias]). Se puede cortar cuando sea: lo ya copiado no se repite. Las que ya están en los dos no se copian.
 */
class CopiaBiblioteca(private val contexto: Context, private val repo: RepositorioSqlite, private val ambito: CoroutineScope) {
    private val _estado = MutableStateFlow(EstadoCopia())
    val estado: StateFlow<EstadoCopia> = _estado.asStateFlow()
    private var tarea: Job? = null

    /** Las de este PC que también tiene el móvil: esas se pueden pasar a él. */
    @Volatile var enElMovil: Set<String> = emptySet()
        private set

    /** Copia lo que falte, si está activado y no se está copiando ya. */
    @Synchronized
    fun empezar(c: ClienteMovil) {
        if (!Ajustes.mismasCanciones) return parar()
        if (tarea?.isActive == true) return
        tarea = ambito.launch(Dispatchers.IO) {
            try {
                pasar(c)
                _estado.update { e -> if (e.falladas == 0) EstadoCopia(alDia = true) else EstadoCopia(error = if (e.falladas == 1) "Una canción no se ha podido copiar" else "${e.falladas} canciones no se han podido copiar") }
            } catch (e: CancellationException) {
                _estado.value = EstadoCopia()
                throw e
            } catch (e: SinSitio) {
                _estado.update { it.copy(copiando = false, cancion = null, error = e.message) }
            } catch (e: ErrorMovil) {
                _estado.update { it.copy(copiando = false, cancion = null, error = if (e.codigo == 404) "Actualiza Ignis Tube en el móvil para copiar música" else e.message) }
            } catch (_: IOException) {
                _estado.update { it.copy(copiando = false, cancion = null, error = "Se ha cortado la conexión con el móvil. Seguirá donde lo dejó cuando vuelva") }
            } catch (e: Exception) {
                _estado.update { it.copy(copiando = false, cancion = null, error = "No se ha podido copiar (${e.message ?: e.javaClass.simpleName})") }
            }
        }
    }

    @Synchronized
    fun parar() { tarea?.cancel(); tarea = null; _estado.value = EstadoCopia() }

    /** Borra los archivos copiados del otro aparato. Los que ya estaban en este no se tocan. */
    suspend fun quitar() = kotlinx.coroutines.withContext(Dispatchers.IO) {
        parar()
        val copias = repo.copias()
        copias.forEach { AlmacenCopias.borrar(contexto, it.uri) }
        repo.quitarCopias(copias.map { it.id })
    }

    private class SinSitio(que: String) : IOException(que)

    private suspend fun pasar(c: ClienteMovil) {
        val suyas = c.canciones(null).canciones
        // Las que se borraron de la carpeta dejan de contar.
        repo.quitarCopias(repo.copias().filterNot { AlmacenCopias.existe(contexto, it.uri) }.map { it.id })
        val propias = repo.propias()
        val gemelas = Copias.gemelas(propias.map { it.first }, suyas.map { it.aDominio(c.base) })
        repo.marcarGemelas(suyas.mapNotNull { s -> gemelas[s.id]?.let { s to it } })
        val hay = repo.idsConArchivo()
        val bajar = suyas.filter { it.id !in hay }

        val mias = propias.map { (x, bytes) -> CancionRed.de(x).copy(bytes = bytes) }
        val plan = c.planCopias(mias)
        enElMovil = mias.map { it.id }.toSet() - plan.faltan.toSet()
        val faltan = plan.faltan.toSet()
        val subir = if (Ajustes.copiarAlMovil) mias.filter { it.id in faltan } else emptyList()
        if (subir.isNotEmpty() && !plan.acepta) throw SinSitio("El móvil no acepta música del PC: actívalo allí en Ajustes → Tele y PC")

        val aBajar = bajar.sumOf(::peso); val aSubir = subir.sumOf(::peso)
        if (aBajar > AlmacenCopias.libre(contexto) - MARGEN) throw SinSitio("No cabe en el PC: hacen falta ${gb(aBajar)}")
        if (aSubir > plan.libre - MARGEN) throw SinSitio("No cabe en el móvil: hacen falta ${gb(aSubir)}")
        _estado.value = EstadoCopia(copiando = bajar.size + subir.size > 0, total = bajar.size + subir.size, bytesTotal = aBajar + aSubir)

        // Dos a la vez: aprovecha la Wi-Fi sin dejar sin ella a lo que esté sonando.
        val permiso = Semaphore(2)
        coroutineScope {
            (bajar.map { x -> suspend { una(x) { cuenta -> traer(c, x, cuenta) } } } + subir.map { x -> suspend { una(x) { cuenta -> llevar(c, x, propias.first { it.first.id == x.id }.first.uri, cuenta) } } })
                .map { hacer -> async { permiso.withPermit { hacer() } } }.awaitAll()
        }
    }

    private suspend fun una(x: CancionRed, hacer: suspend ((Int) -> Unit) -> Unit) {
        coroutineContext.ensureActive()
        _estado.update { it.copy(cancion = "${x.titulo} · ${x.artista}") }
        val yo = coroutineContext
        var leidos = 0L
        try {
            hacer { n -> yo.ensureActive(); leidos += n; _estado.update { it.copy(bytes = it.bytes + n) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Un archivo que no se puede abrir o guardar no para a los demás; quedarse sin conexión, sin permiso o sin sitio, sí.
            val suya = if (e is ErrorMovil) e.codigo == 404 || e.codigo == 500 else e !is IOException || e is java.io.FileNotFoundException || e is java.nio.file.FileSystemException
            if (!suya) throw e
            _estado.update { it.copy(falladas = it.falladas + 1) }
        }
        _estado.update { it.copy(hechas = it.hechas + 1, bytes = it.bytes + (peso(x) - leidos)) }
    }

    private suspend fun traer(c: ClienteMovil, x: CancionRed, cuenta: (Int) -> Unit) {
        AlmacenCopias.yaEsta(x)?.let { repo.guardarCopia(x, it, null, x.bytes); return }
        var total = 0L
        val uri = AlmacenCopias.guardar(contexto, x) { salida -> total = c.bajarAudio(x.id, salida, cuenta) }
        val lrc = try { c.letra(x.id)?.aDominio()?.let { AlmacenCopias.guardarLetra(uri, it) } } catch (_: IOException) { null }
        repo.guardarCopia(x, uri, lrc, total)
    }

    private fun llevar(c: ClienteMovil, x: CancionRed, uri: String, cuenta: (Int) -> Unit) {
        val pfd = try { contexto.contentResolver.openFileDescriptor(android.net.Uri.parse(uri), "r") } catch (_: IOException) { null } ?: return
        pfd.use { p -> java.io.FileInputStream(p.fileDescriptor).use { c.subirAudio(x, it, p.statSize, cuenta) } }
        enElMovil = enElMovil + x.id
    }

    /** Lo que ocupa o, si el móvil no lo dice, lo que suele ocupar. */
    private fun peso(x: CancionRed): Long = if (x.bytes > 0) x.bytes else x.duracionMs * (if (x.formato.lowercase() in SIN_PERDIDA) 110 else 32)

    private fun gb(b: Long) = String.format(java.util.Locale.forLanguageTag("es"), "%.1f GB", b / 1e9)

    private companion object {
        const val MARGEN = 1_000_000_000L
        val SIN_PERDIDA = setOf("flac", "alac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff")
    }
}
