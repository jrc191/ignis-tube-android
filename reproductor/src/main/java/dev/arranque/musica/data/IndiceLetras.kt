package dev.arranque.musica.data

import dev.arranque.musica.domain.BuscadorLetras
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.LetraBuscable
import dev.arranque.musica.domain.LetraEncontrada
import dev.arranque.musica.domain.LetraEncontradaEn
import dev.arranque.musica.domain.LectorLrc
import dev.arranque.musica.domain.Origen
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.ConcurrentHashMap

/** Busca en las letras guardadas. La primera vez las lee todas; después quedan preparadas en memoria. */
internal class IndiceLetras(private val base: BaseMusica, private val leerArchivo: (uri: String) -> Letra?) {
    /** Por el id de la canción (las guardadas en la app) o la dirección de su `.lrc`. Sin letra: [VACIA]. */
    private val preparadas = ConcurrentHashMap<String, LetraBuscable>()

    fun cambiada(id: String) { preparadas.remove(id) }

    private fun guardada(id: String): Letra? =
        base.readableDatabase.rawQuery("SELECT texto FROM letras WHERE cancion_id=?", arrayOf(id)).use { if (it.moveToFirst()) it.getString(0) else null }?.let(LectorLrc::leer)

    fun buscar(frase: String, canciones: List<Cancion>): Flow<List<LetraEncontrada>> = flow {
        val q = BuscadorLetras.normal(frase)
        if (q.length < BuscadorLetras.MINIMO) { emit(emptyList()); return@flow }
        val conLetra = base.readableDatabase.rawQuery("SELECT cancion_id FROM letras", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        val halladas = ArrayList<LetraEncontrada>()
        // La misma canción puede estar en tu biblioteca y además haber sonado desde YouTube: basta con la tuya, que va antes.
        val vistas = HashSet<String>()
        fun anadir(c: Cancion, v: LetraEncontradaEn) { if (vistas.add(BuscadorLetras.normal(c.titulo) + "|" + BuscadorLetras.normal(c.artista))) halladas += LetraEncontrada(c, v.verso, v.ms) }

        val (deApp, otras) = canciones.sortedBy { it.origen == Origen.YOUTUBE }.partition { it.id in conLetra }
        for (c in deApp) {
            if (halladas.size >= BuscadorLetras.MAX) break
            currentCoroutineContext().ensureActive()
            val v = preparadas.getOrPut(c.id) { guardada(c.id)?.let(::LetraBuscable) ?: VACIA }.verso(q)
            if (v >= 0) guardada(c.id)?.let { anadir(c, BuscadorLetras.mostrar(it, v, q)) }
        }
        emit(halladas.toList())
        // Lo que da el móvil a la tele y al PC; con un móvil sin actualizar, nada.
        FuenteRemota.actual?.let { f ->
            val suyas = otras.filter(f::esSuya)
            if (suyas.isNotEmpty()) {
                val porId = suyas.associateBy { it.id }
                f.buscarEnLetras(frase).forEach { h -> porId[h.id]?.let { anadir(it, LetraEncontradaEn(h.verso, h.ms)) } }
                emit(halladas.toList())
            }
        }
        // Los .lrc de las carpetas, uno a uno: la primera vez cuesta, y se va enseñando.
        var dichas = halladas.size
        var hora = System.currentTimeMillis()
        for (c in otras) {
            if (halladas.size >= BuscadorLetras.MAX) break
            val uri = c.lrcUri ?: continue
            currentCoroutineContext().ensureActive()
            val v = preparadas.getOrPut(uri) { leerArchivo(uri)?.let(::LetraBuscable) ?: VACIA }.verso(q)
            if (v >= 0) leerArchivo(uri)?.let { anadir(c, BuscadorLetras.mostrar(it, v, q)) }
            if (halladas.size > dichas && System.currentTimeMillis() - hora > 300) { emit(halladas.toList()); dichas = halladas.size; hora = System.currentTimeMillis() }
        }
        if (halladas.size > dichas) emit(halladas.toList())
    }

    private companion object { val VACIA = LetraBuscable(Letra(emptyList(), false)) }
}
