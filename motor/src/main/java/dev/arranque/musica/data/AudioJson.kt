package dev.arranque.musica.data

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.BandaParam
import dev.arranque.musica.domain.PerfilEq
import dev.arranque.musica.domain.TipoSalida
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
        .put("mono", a.mono).put("limitador", a.limitador).put("preset", a.preset).put("norm", a.normalizacion.name).put("fundido", a.fundidoSeg).put("silencios", a.saltarSilencios).put("bitperfect", a.bitPerfectUsb).put("altaResolucion", a.altaResolucion).put("suave", a.apagadoSuave).put("recordar", a.recordarPosicion).put("silencioFinal", a.quitarSilencioFinal).put("igualarTempo", a.igualarTempo).put("bandas", bandas(a.bandas))
        .put("graves", a.graves.toDouble()).put("espacio", a.espacio.toDouble()).put("crossfeed", a.crossfeed)
        .put("usuario", JSONArray().also { u -> a.presetsUsuario.forEach { u.put(JSONObject().put("nombre", it.nombre).put("preamp", it.preampDb.toDouble()).put("bandas", bandas(it.bandas))) } })
        .put("porSalida", a.eqPorSalida).put("salida", a.salidaActual.name)
        .put("perfiles", JSONObject().also { o -> a.perfilesSalida.forEach { (s, p) -> o.put(s.name, perfil(p)) } })
        .toString()

    private fun perfil(p: PerfilEq) = JSONObject()
        .put("activo", p.activo).put("preamp", p.preampDb.toDouble()).put("auto", p.preampAuto).put("balance", p.balance.toDouble())
        .put("mono", p.mono).put("preset", p.preset).put("bandas", bandas(p.bandas))
        .put("graves", p.graves.toDouble()).put("espacio", p.espacio.toDouble()).put("crossfeed", p.crossfeed)

    private fun leerPerfil(o: JSONObject) = PerfilEq(
        o.optBoolean("activo", false), leerBandas(o.optJSONArray("bandas")).ifEmpty { PresetsEq.bandasBase() },
        o.optDouble("preamp", 0.0).toFloat().coerceIn(-12f, 12f), o.optBoolean("auto", true),
        o.optDouble("balance", 0.0).toFloat().coerceIn(-1f, 1f), o.optBoolean("mono", false), o.optString("preset", PresetsEq.PLANO),
        graves(o), espacio(o), o.optBoolean("crossfeed", false),
    )

    private fun graves(o: JSONObject) = o.optDouble("graves", 0.0).toFloat().coerceIn(0f, dev.arranque.musica.domain.Efectos.MAX_GRAVES)
    private fun espacio(o: JSONObject) = o.optDouble("espacio", 0.0).toFloat().coerceIn(0f, 1f)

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
                fundidoSeg = o.optInt("fundido", 0).coerceIn(0, 12), saltarSilencios = o.optBoolean("silencios", false), bitPerfectUsb = o.optBoolean("bitperfect", false), altaResolucion = o.optBoolean("altaResolucion", true),
                apagadoSuave = o.optBoolean("suave", true), recordarPosicion = o.optBoolean("recordar", true),
                quitarSilencioFinal = o.optBoolean("silencioFinal", false),
                igualarTempo = o.optBoolean("igualarTempo", true),
                eqPorSalida = o.optBoolean("porSalida", false),
                perfilesSalida = o.optJSONObject("perfiles")?.let { p ->
                    TipoSalida.entries.mapNotNull { s -> p.optJSONObject(s.name)?.let { s to leerPerfil(it) } }.toMap()
                } ?: emptyMap(),
                salidaActual = TipoSalida.entries.firstOrNull { it.name == o.optString("salida") } ?: TipoSalida.ALTAVOZ,
                graves = graves(o), espacio = espacio(o), crossfeed = o.optBoolean("crossfeed", false),
            )
        } catch (_: Exception) {
            AjustesAudio()
        }
    }
}
