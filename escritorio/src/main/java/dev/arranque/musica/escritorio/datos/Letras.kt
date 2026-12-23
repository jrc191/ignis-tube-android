package dev.arranque.musica.escritorio.datos

import dev.arranque.musica.data.LetrasEnCadena
import dev.arranque.musica.data.LrcLib
import dev.arranque.musica.data.LyricsOvh
import dev.arranque.musica.data.NetEase
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.LectorLrc
import dev.arranque.musica.domain.Letra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** La letra de una canción: la guardada, la del archivo `.lrc`, la del móvil o la que se encuentre en línea, por ese orden. */
class Letras(private val b: Biblioteca, private val ajustes: AjustesApp, private val delMovil: suspend (Cancion) -> Letra?) {
    private val enLinea = LetrasEnCadena(listOf(LrcLib(), NetEase(), LyricsOvh()))

    suspend fun de(c: Cancion): Letra? {
        val (guardada, buscada) = b.letra(c.id)
        guardada?.let { LectorLrc.leer(it) }?.let { return it }
        c.lrcUri?.let { ruta -> withContext(Dispatchers.IO) { try { File(ruta).takeIf { it.length() < 512 * 1024 }?.readText() } catch (_: Exception) { null } } }
            ?.let { LectorLrc.leer(it) }?.let { return it }
        if (c.uri.startsWith(Biblioteca.ESQUEMA_MOVIL)) try { delMovil(c)?.let { return it } } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        return if (buscada || !ajustes.letraEnLinea) null else buscar(c)
    }

    /** La busca en línea aunque ya se hubiera buscado. Null si no está o no hay red (entonces se podrá volver a buscar). */
    suspend fun buscar(c: Cancion): Letra? {
        dev.arranque.musica.presentation.Ajustes.letraNetease = ajustes.letraNetease
        val texto = try { enLinea.buscar(c) } catch (e: CancellationException) { throw e } catch (_: Exception) { return null }
        b.guardarLetra(c.id, texto)
        return texto?.let { LectorLrc.leer(it) }
    }

    /** Una letra pegada a mano; vacía la quita. */
    suspend fun guardar(c: Cancion, texto: String) = b.guardarLetra(c.id, texto.take(100_000).ifBlank { null })
}
