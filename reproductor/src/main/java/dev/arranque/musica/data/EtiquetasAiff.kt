package dev.arranque.musica.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.ApicFrame
import androidx.media3.extractor.metadata.id3.Id3Decoder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import dev.arranque.musica.domain.CabeceraAiff

/** Duración, etiquetas (ID3 o las propias del formato) y portada de un AIFF, que Android no lee. */
@OptIn(UnstableApi::class)
internal object EtiquetasAiff {
    private fun marcos(contexto: Context, uri: Uri): Pair<CabeceraAiff.Datos, List<Any>>? = LectorUri.usar(contexto, uri) { l ->
        val d = CabeceraAiff.leer(l) ?: return@usar null
        val m = d.id3?.let { (pos, n) -> l.leer(pos, n).takeIf { it.size == n }?.let { Id3Decoder().decode(it, n) } }
        d to (0 until (m?.length() ?: 0)).map { m!!.get(it) }
    }

    fun leer(contexto: Context, uri: Uri): Etiquetas? {
        val (d, m) = marcos(contexto, uri) ?: return null
        fun t(vararg ids: String) = ids.firstNotNullOfOrNull { id -> m.filterIsInstance<TextInformationFrame>().firstOrNull { it.id == id }?.values?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } }
        return Etiquetas(
            titulo = t("TIT2", "TT2") ?: d.nombre, artista = t("TPE1", "TP1", "TPE2", "TP2") ?: d.autor, album = t("TALB", "TAL"), duracionMs = d.audio.duracionMs,
            pista = t("TRCK", "TRK")?.substringBefore('/')?.toIntOrNull() ?: 0,
            anio = t("TDRC", "TYER", "TYE")?.take(4)?.toIntOrNull()?.takeIf { it > 0 } ?: 0, genero = t("TCON", "TCO")?.take(60) ?: "",
        )
    }

    fun audio(contexto: Context, uri: Uri): CabeceraAiff.Audio? = LectorUri.usar(contexto, uri) { CabeceraAiff.leer(it)?.audio }

    fun portada(contexto: Context, uri: Uri): ByteArray? = marcos(contexto, uri)?.second?.filterIsInstance<ApicFrame>()?.let { l -> l.firstOrNull { it.pictureType == 3 } ?: l.firstOrNull() }?.pictureData
}
