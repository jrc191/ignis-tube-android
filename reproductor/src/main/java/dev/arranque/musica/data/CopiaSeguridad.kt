package dev.arranque.musica.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.DetectorDuplicados
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Copia de seguridad en un solo archivo JSON (listas con su mezcla guardada y lo descartado en «Descubrir», mezclas de los mixes, transiciones elegidas,
 * favoritas, etiquetas corregidas, canciones ocultas, estadísticas y letras) y listas `.m3u`. El archivo lo guardas tú donde quieras; la app no lo sube a ningún sitio. Al restaurar se FUSIONA con lo
 * que ya hay (nunca borra ni duplica), y las canciones se reencuentran aunque el móvil sea otro: por id o, si no, por título,
 * artista y duración.
 */
class CopiaSeguridad(private val contexto: Context, private val base: BaseMusica, private val alCambiar: () -> Unit) {
    private companion object {
        const val MAX_BYTES = 30 * 1024 * 1024
    }

    private fun consulta(sql: String, vararg args: String, fila: (Cursor) -> Unit) {
        base.readableDatabase.rawQuery(sql, args.ifEmpty { null }).use { while (it.moveToNext()) fila(it) }
    }

    // ---------------- Copia completa ----------------

    suspend fun exportar(destino: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val refs = JSONObject()
            fun ref(id: String) {
                if (refs.has(id)) return
                consulta("SELECT titulo,artista,album,duracion FROM canciones WHERE id=?", id) {
                    refs.put(id, JSONObject().put("t", it.getString(0)).put("a", it.getString(1)).put("al", it.getString(2)).put("d", it.getLong(3)))
                }
            }
            val listas = JSONArray()
            consulta("SELECT id,nombre,descripcion,portada_cancion FROM listas ORDER BY nombre") { c ->
                val ids = JSONArray()
                consulta("SELECT cancion_id FROM lista_canciones WHERE lista_id=? ORDER BY orden", c.getLong(0).toString()) { ids.put(it.getString(0)); ref(it.getString(0)) }
                // La mezcla guardada de la lista (el orden de «Reproducir mezclada», también el puesto a mano).
                val mezcla = JSONArray()
                consulta("SELECT cancion_id FROM mezclas WHERE lista_id=? ORDER BY posicion", c.getLong(0).toString()) { mezcla.put(it.getString(0)); ref(it.getString(0)) }
                // Lo descartado en «Descubrir» para esta lista (solo lo que sigue en la biblioteca).
                val descartadas = JSONArray()
                consulta("SELECT d.cancion_id FROM descartes d JOIN canciones s ON s.id=d.cancion_id WHERE d.lista_id=?", c.getLong(0).toString()) {
                    descartadas.put(it.getString(0)); ref(it.getString(0))
                }
                listas.put(
                    JSONObject().put("nombre", c.getString(1)).put("descripcion", c.getString(2)).put("portada_cancion", c.getString(3) ?: JSONObject.NULL)
                        .put("canciones", ids).put("mezcla", mezcla).put("descartadas", descartadas)
                )
            }
            // Mezclas guardadas de los mixes automáticos, por su clave («auto:favoritas», «artista:…»).
            val mezclasMix = JSONObject()
            consulta("SELECT clave,cancion_id FROM mezclas_mix ORDER BY clave,posicion") {
                ref(it.getString(1))
                (mezclasMix.optJSONArray(it.getString(0)) ?: JSONArray().also { a -> mezclasMix.put(it.getString(0), a) }).put(it.getString(1))
            }
            // Transiciones elegidas entre dos canciones: estilo, duración, puntos de salida y entrada y curvas.
            val transiciones = JSONArray()
            consulta("SELECT de_id,a_id,estilo,segundos,salida_ms,entrada_ms,duracion_ms,curvas FROM transiciones") {
                ref(it.getString(0)); ref(it.getString(1))
                fun largo(i: Int): Any = if (it.isNull(i)) JSONObject.NULL else it.getLong(i)
                transiciones.put(
                    JSONObject().put("de", it.getString(0)).put("a", it.getString(1)).put("estilo", it.getString(2)).put("segundos", it.getInt(3))
                        .put("salida", largo(4)).put("entrada", largo(5)).put("duracion", largo(6)).put("curvas", it.getString(7) ?: JSONObject.NULL)
                )
            }
            // Archivos elegidos a mano para canciones de YouTube Music (sin archivo: siempre la de YouTube).
            val versiones = JSONArray()
            consulta("SELECT enlinea_id,cancion_id FROM versiones_elegidas") {
                if (!it.isNull(1)) ref(it.getString(1))
                versiones.put(JSONObject().put("enlinea", it.getString(0)).put("id", it.getString(1) ?: JSONObject.NULL))
            }
            val favoritos = JSONArray(); consulta("SELECT cancion_id FROM favoritos") { favoritos.put(it.getString(0)); ref(it.getString(0)) }
            val ocultas = JSONArray(); consulta("SELECT cancion_id FROM ocultas") { ocultas.put(it.getString(0)); ref(it.getString(0)) }
            val etiquetas = JSONArray()
            consulta("SELECT cancion_id,titulo,artista,album FROM etiquetas_propias") {
                ref(it.getString(0))
                etiquetas.put(JSONObject().put("id", it.getString(0)).put("t", it.getString(1) ?: JSONObject.NULL).put("a", it.getString(2) ?: JSONObject.NULL).put("al", it.getString(3) ?: JSONObject.NULL))
            }
            val escuchas = JSONArray()
            consulta("SELECT cancion_id,veces,ms,ultima FROM escuchas") {
                ref(it.getString(0)); escuchas.put(JSONObject().put("id", it.getString(0)).put("v", it.getInt(1)).put("ms", it.getLong(2)).put("u", it.getLong(3)))
            }
            val dias = JSONArray()
            consulta("SELECT cancion_id,dia,hora,veces,ms FROM escuchas_dia") {
                ref(it.getString(0)); dias.put(JSONObject().put("id", it.getString(0)).put("d", it.getLong(1)).put("h", it.getInt(2)).put("v", it.getInt(3)).put("ms", it.getLong(4)))
            }
            // Las listas por reglas no nombran canciones: van tal cual.
            val reglas = JSONArray()
            consulta("SELECT datos FROM listas_reglas") { reglas.put(it.getString(0)) }
            val letras = JSONArray()
            consulta("SELECT cancion_id,texto FROM letras") { ref(it.getString(0)); letras.put(JSONObject().put("id", it.getString(0)).put("texto", it.getString(1))) }

            val raiz = JSONObject().put("app", "IgnisMusica").put("version", 2).put("fecha", System.currentTimeMillis())
                .put("canciones", refs).put("listas", listas).put("favoritos", favoritos).put("ocultas", ocultas)
                .put("etiquetas", etiquetas).put("escuchas", escuchas).put("escuchas_dia", dias).put("letras", letras)
                .put("mezclas_mix", mezclasMix).put("transiciones", transiciones).put("versiones", versiones).put("listas_reglas", reglas)
            contexto.contentResolver.openOutputStream(destino, "wt")?.use { it.write(raiz.toString().toByteArray(Charsets.UTF_8)) } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun norm(t: String) = DetectorDuplicados.normalizarTitulo(t) + "|"

    suspend fun importar(origen: Uri): String = withContext(Dispatchers.IO) {
        val raiz = try {
            val texto = contexto.contentResolver.openInputStream(origen)?.use { String(it.leerHasta(MAX_BYTES), Charsets.UTF_8) } ?: return@withContext "No se pudo abrir el archivo"
            JSONObject(texto)
        } catch (_: Exception) {
            return@withContext "Ese archivo no es una copia de Ignis Música"
        }
        if (raiz.optString("app") != "IgnisMusica") return@withContext "Ese archivo no es una copia de Ignis Música"

        val db = base.writableDatabase
        val presentes = HashSet<String>()
        val porClave = HashMap<String, MutableList<Pair<String, Long>>>()
        consulta("SELECT id,titulo,artista,duracion FROM canciones") {
            presentes += it.getString(0)
            porClave.getOrPut(norm(it.getString(1)) + Artistas.clave(Artistas.separar(it.getString(2)).first())) { ArrayList() }.add(it.getString(0) to it.getLong(3))
        }
        val refs = raiz.optJSONObject("canciones") ?: JSONObject()
        val cache = HashMap<String, String?>()
        var perdidas = 0
        fun mapear(id: String): String? = cache.getOrPut(id) {
            if (id in presentes) return@getOrPut id
            val r = refs.optJSONObject(id) ?: return@getOrPut null
            val k = norm(r.optString("t")) + Artistas.clave(Artistas.separar(r.optString("a")).first())
            porClave[k]?.firstOrNull { abs(it.second - r.optLong("d")) <= 3000 }?.first
        }.also { if (it == null) perdidas++ }

        var nListas = 0; var nFav = 0; var nStats = 0; var nMezclas = 0; var nTransiciones = 0
        /** Guarda una mezcla si ese sitio aún no tiene ninguna (nunca pisa la de este móvil). */
        fun restaurarMezcla(tabla: String, columna: String, valor: Any, ids: JSONArray?) {
            if (ids == null || ids.length() < 2) return
            val hay = db.rawQuery("SELECT COUNT(*) FROM $tabla WHERE $columna=?", arrayOf(valor.toString())).use { it.moveToFirst(); it.getInt(0) > 0 }
            if (hay) return
            val mapeadas = (0 until ids.length()).mapNotNull { mapear(ids.getString(it)) }.distinct()
            if (mapeadas.size < 2) return
            mapeadas.forEachIndexed { i, id ->
                db.insert(tabla, null, ContentValues().apply {
                    if (valor is Long) put(columna, valor) else put(columna, valor.toString())
                    put("posicion", i); put("cancion_id", id)
                })
            }
            nMezclas++
        }
        db.beginTransaction()
        try {
            val listas = raiz.optJSONArray("listas") ?: JSONArray()
            for (i in 0 until listas.length()) {
                val l = listas.getJSONObject(i)
                val nombre = l.optString("nombre").trim().take(80).ifEmpty { continue }
                var lid = db.rawQuery("SELECT id FROM listas WHERE nombre=?", arrayOf(nombre)).use { if (it.moveToFirst()) it.getLong(0) else -1L }
                if (lid < 0) {
                    lid = db.insert("listas", null, ContentValues().apply { put("nombre", nombre); put("descripcion", l.optString("descripcion").take(300)) })
                    nListas++
                }
                var orden = db.rawQuery("SELECT COALESCE(MAX(orden),-1)+1 FROM lista_canciones WHERE lista_id=?", arrayOf(lid.toString())).use { it.moveToFirst(); it.getInt(0) }
                val ids = l.optJSONArray("canciones") ?: JSONArray()
                for (k in 0 until ids.length()) {
                    val nuevo = mapear(ids.getString(k)) ?: continue
                    val v = ContentValues().apply { put("lista_id", lid); put("cancion_id", nuevo); put("orden", orden) }
                    if (db.insertWithOnConflict("lista_canciones", null, v, SQLiteIgnore) != -1L) orden++
                }
                l.optString("portada_cancion").takeIf { it.isNotEmpty() && it != "null" }?.let { p -> mapear(p)?.let { m ->
                    db.execSQL("UPDATE listas SET portada_cancion=? WHERE id=? AND portada IS NULL AND portada_cancion IS NULL", arrayOf<Any>(m, lid))
                } }
                restaurarMezcla("mezclas", "lista_id", lid, l.optJSONArray("mezcla"))
                l.optJSONArray("descartadas")?.let { a ->
                    for (k in 0 until a.length()) mapear(a.getString(k))?.let { id ->
                        db.insertWithOnConflict("descartes", null, ContentValues().apply { put("lista_id", lid); put("cancion_id", id) }, SQLiteIgnore)
                    }
                }
            }
            raiz.optJSONObject("mezclas_mix")?.let { m -> for (clave in m.keys()) restaurarMezcla("mezclas_mix", "clave", clave, m.optJSONArray(clave)) }
            raiz.optJSONArray("transiciones")?.let { a -> for (i in 0 until a.length()) {
                val t = a.getJSONObject(i)
                val de = mapear(t.getString("de")) ?: continue
                val hacia = mapear(t.getString("a")) ?: continue
                fun largo(clave: String): Long? = if (t.isNull(clave)) null else t.optLong(clave)
                val v = ContentValues().apply {
                    put("de_id", de); put("a_id", hacia); put("estilo", t.getString("estilo")); put("segundos", t.optInt("segundos", 8))
                    put("salida_ms", largo("salida")); put("entrada_ms", largo("entrada")); put("duracion_ms", largo("duracion"))
                    put("curvas", if (t.isNull("curvas")) null else t.optString("curvas"))
                }
                // Si este móvil ya tiene una elegida para esa pareja, se queda la suya.
                if (db.insertWithOnConflict("transiciones", null, v, SQLiteIgnore) != -1L) nTransiciones++
            } }
            raiz.optJSONArray("versiones")?.let { a -> for (i in 0 until a.length()) {
                val v = a.getJSONObject(i)
                val id = if (v.isNull("id")) null else mapear(v.getString("id")) ?: continue
                db.insertWithOnConflict("versiones_elegidas", null, ContentValues().apply { put("enlinea_id", v.getString("enlinea")); put("cancion_id", id) }, SQLiteIgnore)
            } }
            raiz.optJSONArray("listas_reglas")?.let { a -> for (i in 0 until a.length()) dev.arranque.musica.domain.ListaPorReglas.leer(a.getString(i))?.let { l ->
                db.insertWithOnConflict("listas_reglas", null, ContentValues().apply { put("id", l.id); put("datos", a.getString(i)) }, SQLiteIgnore)
            } }
            raiz.optJSONArray("favoritos")?.let { a -> for (i in 0 until a.length()) mapear(a.getString(i))?.let { m ->
                if (db.insertWithOnConflict("favoritos", null, ContentValues().apply { put("cancion_id", m); put("fecha", System.currentTimeMillis()) }, SQLiteIgnore) != -1L) nFav++
            } }
            raiz.optJSONArray("ocultas")?.let { a -> for (i in 0 until a.length()) mapear(a.getString(i))?.let { m ->
                db.insertWithOnConflict("ocultas", null, ContentValues().apply { put("cancion_id", m) }, SQLiteIgnore)
            } }
            raiz.optJSONArray("etiquetas")?.let { a -> for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                mapear(e.getString("id"))?.let { m ->
                    val v = ContentValues().apply { put("cancion_id", m) }
                    for ((col, clave) in listOf("titulo" to "t", "artista" to "a", "album" to "al")) e.optString(clave).takeIf { it.isNotEmpty() && it != "null" }?.let { v.put(col, it.take(200)) }
                    db.insertWithOnConflict("etiquetas_propias", null, v, SQLiteIgnore)
                }
            } }
            raiz.optJSONArray("escuchas")?.let { a -> for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                mapear(e.getString("id"))?.let { m ->
                    // Se queda con el mayor de los dos valores: restaurar dos veces, o en un móvil que ya escuchó, no suma de más.
                    val previo = db.rawQuery("SELECT veces,ms,ultima FROM escuchas WHERE cancion_id=?", arrayOf(m)).use { if (it.moveToFirst()) Triple(it.getInt(0), it.getLong(1), it.getLong(2)) else null }
                    val v = ContentValues().apply {
                        put("cancion_id", m); put("veces", maxOf(e.optInt("v"), previo?.first ?: 0))
                        put("ms", maxOf(e.optLong("ms"), previo?.second ?: 0L)); put("ultima", maxOf(e.optLong("u"), previo?.third ?: 0L))
                    }
                    db.insertWithOnConflict("escuchas", null, v, SQLiteReplace); nStats++
                }
            } }
            raiz.optJSONArray("escuchas_dia")?.let { a -> for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                mapear(e.getString("id"))?.let { m ->
                    val dia = e.optLong("d").toString(); val hora = e.optInt("h").toString()
                    val previo = db.rawQuery("SELECT veces,ms FROM escuchas_dia WHERE cancion_id=? AND dia=? AND hora=?", arrayOf(m, dia, hora)).use { if (it.moveToFirst()) it.getInt(0) to it.getLong(1) else null }
                    val v = ContentValues().apply {
                        put("cancion_id", m); put("dia", e.optLong("d")); put("hora", e.optInt("h"))
                        put("veces", maxOf(e.optInt("v"), previo?.first ?: 0)); put("ms", maxOf(e.optLong("ms"), previo?.second ?: 0L))
                    }
                    db.insertWithOnConflict("escuchas_dia", null, v, SQLiteReplace)
                }
            } }
            raiz.optJSONArray("letras")?.let { a -> for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                mapear(e.getString("id"))?.let { m ->
                    db.insertWithOnConflict("letras", null, ContentValues().apply { put("cancion_id", m); put("texto", e.optString("texto").take(100_000)) }, SQLiteIgnore)
                }
            } }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
            return@withContext "La copia está dañada o incompleta; no se ha cambiado nada"
        } finally {
            db.endTransaction()
        }
        alCambiar()
        buildString {
            append("Copia restaurada")
            append(": $nListas listas nuevas, $nFav favoritas nuevas, $nStats canciones con estadísticas")
            if (nMezclas > 0 || nTransiciones > 0) append(", $nMezclas mezclas y $nTransiciones transiciones")
            if (perdidas > 0) append(". $perdidas referencias a canciones que no están en este aparato se han omitido")
        }
    }

    // ---------------- Listas .m3u ----------------

    private fun nombreArchivo(uri: String) = Uri.decode(uri).substringAfterLast('/').substringAfterLast(':')

    suspend fun exportarM3u(listaId: Long, destino: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val sb = StringBuilder("#EXTM3U\n")
            consulta(
                "SELECT COALESCE(e.titulo,c.titulo),COALESCE(e.artista,c.artista),c.duracion,c.uri FROM lista_canciones lc " +
                    "JOIN canciones c ON c.id=lc.cancion_id LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE lc.lista_id=? ORDER BY lc.orden", listaId.toString(),
            ) {
                // Los archivos de este móvil se identifican por una dirección interna sin sentido fuera de él: se escribe el nombre del archivo.
                sb.append("#EXTINF:${it.getLong(2) / 1000},${it.getString(1)} - ${it.getString(0)}\n${nombreArchivo(it.getString(3))}\n")
            }
            contexto.contentResolver.openOutputStream(destino, "wt")?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Crea una lista con lo que se reconozca de un `.m3u` (por «Artista - Título» o por nombre de archivo). */
    suspend fun importarM3u(origen: Uri, nombreLista: String, canciones: List<Cancion>, crearLista: (String) -> Long, anadir: (Long, String) -> Unit): String = withContext(Dispatchers.IO) {
        val texto = try {
            contexto.contentResolver.openInputStream(origen)?.use { String(it.leerHasta(4 * 1024 * 1024), Charsets.UTF_8) } ?: return@withContext "No se pudo abrir el archivo"
        } catch (_: Exception) {
            return@withContext "No se pudo leer el archivo"
        }
        val porArchivo = canciones.groupBy { nombreArchivo(it.uri).lowercase() }
        val porTitulo = canciones.groupBy { DetectorDuplicados.normalizarTitulo(it.titulo) }
        val elegidas = ArrayList<String>()
        var info: String? = null
        var sinEncontrar = 0
        for (linea in texto.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            if (linea.startsWith("#EXTINF", true)) { info = linea.substringAfter(',', ""); continue }
            if (linea.startsWith("#")) continue
            var c: Cancion? = porArchivo[nombreArchivo(linea).lowercase()]?.firstOrNull()
            if (c == null && info != null) {
                val artista = info.substringBefore(" - ", "").trim()
                val titulo = info.substringAfter(" - ", info).trim()
                val cand = porTitulo[DetectorDuplicados.normalizarTitulo(titulo)].orEmpty()
                c = cand.firstOrNull { x -> artista.isNotEmpty() && x.artistas.any { Artistas.clave(it) in Artistas.clave(artista) || Artistas.clave(artista) in Artistas.clave(it) } } ?: cand.singleOrNull()
            }
            info = null
            if (c != null) elegidas += c.id else sinEncontrar++
        }
        if (elegidas.isEmpty()) return@withContext "No se reconoció ninguna canción de ese archivo en tu biblioteca"
        val id = crearLista(nombreLista.take(80))
        elegidas.distinct().forEach { anadir(id, it) }
        "Lista «$nombreLista» creada con ${elegidas.distinct().size} canciones" + if (sinEncontrar > 0) " ($sinEncontrar no están en tu biblioteca)" else ""
    }
}

private const val SQLiteIgnore = 4
private const val SQLiteReplace = 5
