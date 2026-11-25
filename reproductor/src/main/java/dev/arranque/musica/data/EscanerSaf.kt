package dev.arranque.musica.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dev.arranque.musica.domain.Formatos

/** Un fichero de audio encontrado en una carpeta elegida con el selector del sistema. */
class Hallazgo(val uri: String, val nombre: String, val modificado: Long, val tamano: Long, val lrcUri: String?)

/** Recorre un árbol de documentos (SAF) buscando audio y letras `.lrc` hermanas. Lanza excepción si la carpeta no se puede leer. */
class EscanerSaf(private val contexto: Context) {
    private val maxFicheros = 20_000
    private val maxProfundidad = 12

    fun escanear(arbol: Uri): List<Hallazgo> {
        val salida = ArrayList<Hallazgo>()
        val raiz = DocumentsContract.getTreeDocumentId(arbol)
        recorrer(arbol, raiz, 0, salida)
        return salida
    }

    private fun recorrer(arbol: Uri, docId: String, nivel: Int, salida: MutableList<Hallazgo>) {
        if (nivel > maxProfundidad || salida.size >= maxFicheros) return
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, docId)
        val proyeccion = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val audios = ArrayList<Hallazgo>()
        val letras = HashMap<String, String>() // nombre sin extensión (minúsculas) → uri
        val subcarpetas = ArrayList<String>()
        val cursor = contexto.contentResolver.query(hijos, proyeccion, null, null, null)
            ?: throw IllegalStateException("Carpeta no disponible")
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val nombre = c.getString(1) ?: continue
                val mime = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) { subcarpetas += id; continue }
                val uri = DocumentsContract.buildDocumentUriUsingTree(arbol, id).toString()
                val ext = Formatos.extensionDe(nombre)
                when {
                    ext == "lrc" -> letras[nombre.substringBeforeLast('.').lowercase()] = uri
                    Formatos.esAudio(nombre) -> audios += Hallazgo(uri, nombre, c.getLong(3), c.getLong(4), null)
                }
            }
        }
        for (a in audios) {
            val lrc = letras[a.nombre.substringBeforeLast('.').lowercase()]
            salida += if (lrc != null) Hallazgo(a.uri, a.nombre, a.modificado, a.tamano, lrc) else a
        }
        for (s in subcarpetas) recorrer(arbol, s, nivel + 1, salida)
    }
}
