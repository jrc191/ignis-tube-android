package dev.arranque.musica.data

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.BandaParam
import dev.arranque.musica.domain.PresetUsuario
import dev.arranque.musica.domain.PresetsEq
import dev.arranque.musica.domain.TipoBanda
import org.json.JSONArray
import org.json.JSONObject

/** Guardado de los ajustes de sonido (en las preferencias de la app, nunca fuera del móvil). */
object AudioJson {
    private fun banda(b: BandaParam) = JSONObject().put("hz", b.hz).put("db", b.db.toDouble()).put("q", b.q.toDouble()).put("t", b.tipo.name)
    private fun bandas(l: List<BandaParam>) = JSONArray().also { a -> l.forEach { a.put(banda(it)) } }

    fun escribir(a: AjustesAudio): String = JSONObject()
        .put("activo", a.activo).put("preamp", a.preampDb.toDouble()).put("auto", a.preampAuto).put("balance", a.balance.toDouble())
        .put("mono", a.mono).put("limitador", a.limitador).put("preset", a.preset).put("norm", a.normalizacion.name).put("fundido", a.fundidoSeg).put("silencios", a.saltarSilencios).put("bitperfect", a.bitPerfectUsb).put("suave", a.apagadoSuave).put("recordar", a.recordarPosicion).put("silencioFinal", a.quitarSilencioFinal).put("igualarTempo", a.igualarTempo).put("bandas", bandas(a.bandas))
        .put("usuario", JSONArray().also { u -> a.presetsUsuario.forEach { u.put(JSONObject().put("nombre", it.nombre).put("preamp", it.preampDb.toDouble()).put("bandas", bandas(it.bandas))) } })
        .toString()

    private fun leerBandas(a: JSONArray?): List<BandaParam> {
        if (a == null) return emptyList()
        return (0 until minOf(a.length(), PresetsEq.MAX_BANDAS)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            BandaParam(
                o.optInt("hz", 1000).coerceIn(20, 20000), o.optDouble("db", 0.0).toFloat().coerceIn(-PresetsEq.MAX_DB, PresetsEq.MAX_DB),
                o.optDouble("q", 1.41).toFloat().coerceIn(0.1f, 20f), TipoBanda.entries.firstOrNull { it.name == o.optString("t") } ?: TipoBanda.PICO,
            )
        }
    }

    fun leer(texto: String?): AjustesAudio {
        if (texto.isNullOrBlank()) return AjustesAudio()
        return try {
            val o = JSONObject(texto)
            val b = leerBandas(o.optJSONArray("bandas")).ifEmpty { PresetsEq.bandasBase() }
            val usuario = o.optJSONArray("usuario")?.let { u ->
                (0 until minOf(u.length(), 30)).mapNotNull { i ->
                    val p = u.optJSONObject(i) ?: return@mapNotNull null
                    val n = p.optString("nombre").trim().take(40).ifEmpty { return@mapNotNull null }
                    PresetUsuario(n, leerBandas(p.optJSONArray("bandas")), p.optDouble("preamp", 0.0).toFloat().coerceIn(-12f, 12f))
                }
            } ?: emptyList()
            AjustesAudio(
                o.optBoolean("activo", false), b, o.optDouble("preamp", 0.0).toFloat().coerceIn(-12f, 12f), o.optBoolean("auto", true),
                o.optDouble("balance", 0.0).toFloat().coerceIn(-1f, 1f), o.optBoolean("mono", false), o.optBoolean("limitador", true),
                o.optString("preset", PresetsEq.PLANO), usuario,
                normalizacion = dev.arranque.musica.domain.Normalizacion.entries.firstOrNull { it.name == o.optString("norm") } ?: dev.arranque.musica.domain.Normalizacion.NO,
                fundidoSeg = o.optInt("fundido", 0).coerceIn(0, 12), saltarSilencios = o.optBoolean("silencios", false), bitPerfectUsb = o.optBoolean("bitperfect", false),
                apagadoSuave = o.optBoolean("suave", true), recordarPosicion = o.optBoolean("recordar", true),
                quitarSilencioFinal = o.optBoolean("silencioFinal", false),
                igualarTempo = o.optBoolean("igualarTempo", true),
            )
        } catch (_: Exception) {
            AjustesAudio()
        }
    }
}
