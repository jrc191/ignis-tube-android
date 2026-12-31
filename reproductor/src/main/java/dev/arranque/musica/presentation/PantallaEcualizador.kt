package dev.arranque.musica.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Efectos
import dev.arranque.musica.domain.BandaParam
import dev.arranque.musica.domain.Dsp
import dev.arranque.musica.domain.PresetUsuario
import dev.arranque.musica.domain.PresetsEq
import dev.arranque.musica.domain.TipoBanda
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private fun textoHz(hz: Int) = if (hz >= 1000) "${"%.1f".format(hz / 1000f).removeSuffix(".0")} kHz" else "$hz Hz"
private fun textoDb(db: Float) = "${if (db > 0.05f) "+" else ""}${"%.1f".format(db)} dB"

/** Cualquier cambio a mano en las bandas deja el ecualizador activo y en «Personalizado». */
private fun AjustesAudio.conBandas(b: List<BandaParam>) = copy(bandas = b, preset = PresetsEq.PERSONALIZADO, activo = true)

@Composable
private fun colorDeslizador() = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde)

/**
 * Ecualizador paramétrico para quien quiere afinar de verdad: hasta 12 bandas con frecuencia, ganancia, Q y tipo de filtro,
 * curva de respuesta en vivo, presets propios, preamplificación, balance, mono y limitador. Se procesa dentro de la app
 * (en coma flotante), así que da igual la salida: altavoz, Bluetooth o DAC USB.
 */
@Composable
internal fun VistaEcualizador(rep: ReproductorViewModel) {
    val real by rep.audio.collectAsState()
    // Lo que se dibuja: al cambiar de preset, las ganancias viajan suavemente; al arrastrar, siguen al dedo sin retraso.
    val a = real.copy(bandas = bandasAnimadas(real.bandas, real.preset))
    var parametrico by rememberSaveable { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }
    val pro = Ajustes.eqPro
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.Ecualizador, null, tint = Paleta.Primario)
            Spacer(Modifier.width(10.dp))
            Text("Ecualizador", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Switch(a.activo, { v -> rep.cambiarAudio { it.copy(activo = v) } }, colors = coloresInterruptor())
        }
        // Ecualizador por salida: cada una (altavoz, cable, Bluetooth, USB) guarda el suyo y se cambia sola al conectar otra.
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).fillMaxWidth()
                .clickable { rep.cambiarAudio { it.copy(eqPorSalida = !it.eqPorSalida) } }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Iconos.Auriculares, null, tint = Paleta.TextoSec)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Uno por cada salida", fontSize = 15.sp)
                Text(
                    if (real.eqPorSalida) "Estás ajustando el de: ${real.salidaActual.etiqueta}" else "El mismo para el altavoz, los auriculares y el Bluetooth",
                    fontSize = 12.sp, color = Paleta.TextoSec,
                )
            }
            Switch(real.eqPorSalida, { v -> rep.cambiarAudio { it.copy(eqPorSalida = v) } }, colors = coloresInterruptor())
        }
        // Sencillo: presets y tres deslizadores. Pro: todas las bandas, Q, tipos de filtro y ajustes de sonido.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipFiltro("Sencillo", !pro) { Ajustes.fijarEqPro(false) }
            ChipFiltro("Pro", pro) { Ajustes.fijarEqPro(true) }
        }

        CurvaRespuesta(a.bandas, a.activo)
        val anim = Animacion.ECUALIZADOR

        // Presets: los de serie, los propios y guardar el actual.
        FilaDeslizante(Modifier.aSangre(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ChipFiltro("Personalizado", a.preset == PresetsEq.PERSONALIZADO, if (a.preset == PresetsEq.PERSONALIZADO) Iconos.Check else null) {} }
            items(PresetsEq.nombres, key = { "s$it" }) { n ->
                ChipFiltro(n, a.preset == n, if (a.preset == n) Iconos.Check else null) { rep.cambiarAudio { it.copy(bandas = PresetsEq.bandasDe(n), preset = n, activo = true, preampDb = 0f) } }
            }
            items(a.presetsUsuario, key = { "u${it.nombre}" }) { p ->
                ChipFiltro(p.nombre, a.preset == "★" + p.nombre, if (a.preset == "★" + p.nombre) Iconos.Check else null) {
                    rep.cambiarAudio { it.copy(bandas = p.bandas, preampDb = p.preampDb, preset = "★" + p.nombre, activo = true) }
                }
            }
            item { ChipFiltro("Guardar actual", false, Iconos.Mas) { guardando = true } }
        }
        val presetPropio = a.presetsUsuario.firstOrNull { a.preset == "★" + it.nombre }
        var ultimoPropio by remember { mutableStateOf(presetPropio) }
        if (presetPropio != null) ultimoPropio = presetPropio
        androidx.compose.animation.AnimatedVisibility(
            presetPropio != null,
            enter = androidx.compose.animation.expandVertically(anim.specFinita(tween(ms(180)))) + androidx.compose.animation.fadeIn(anim.specFinita(tween(ms(160)))),
            exit = androidx.compose.animation.shrinkVertically(anim.specFinita(tween(ms(160)))) + androidx.compose.animation.fadeOut(anim.specFinita(tween(ms(120)))),
        ) {
            ultimoPropio?.let { p ->
                TextButton(onClick = { rep.cambiarAudio { it.copy(presetsUsuario = it.presetsUsuario - p, preset = PresetsEq.PERSONALIZADO) } }) {
                    Text("Borrar el preset «${p.nombre}»", color = Paleta.Error, fontSize = 13.sp)
                }
            }
        }

        // Sencillo ↔ Pro con fundido y el alto ajustándose suavemente.
        androidx.compose.animation.AnimatedContent(
            pro, label = "eq-modo",
            transitionSpec = {
                if (!anim.activa) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else androidx.compose.animation.fadeIn(tween(ms(200), delayMillis = ms(60))) togetherWith androidx.compose.animation.fadeOut(tween(ms(120)))
            },
        ) { esPro ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!esPro) {
            EcualizadorSencillo(a, rep)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipFiltro("Gráfico", !parametrico) { parametrico = false }
                ChipFiltro("Paramétrico", parametrico) { parametrico = true }
                Spacer(Modifier.weight(1f))
                ChipFiltro("Restablecer", false) { rep.cambiarAudio { it.copy(bandas = PresetsEq.bandasBase(), preset = PresetsEq.PLANO, preampDb = 0f, balance = 0f, mono = false) } }
            }
            androidx.compose.animation.AnimatedContent(
                parametrico, label = "eq-tipo",
                transitionSpec = {
                    if (!anim.activa) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                    else androidx.compose.animation.fadeIn(tween(ms(200), delayMillis = ms(60))) togetherWith androidx.compose.animation.fadeOut(tween(ms(120)))
                },
            ) { par -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { if (!par) BandasGraficas(a, rep) else BandasParametricas(a, rep) } }
            AjustesExtra(a, rep)
            Text("Normalización de volumen, fundido, saltar silencios y USB bit-perfect: Ajustes → Sonido.", fontSize = 12.sp, color = Paleta.TextoSec)
            Text(
                "El ecualizador se aplica dentro de la app, con cálculo en 64 bits sobre el audio original (sin bajarlo a 16 bits), " +
                    "así que funciona igual con altavoz, Bluetooth o un DAC por USB.",
                fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
        }
        }
        TarjetaEfectos(a, rep)
        Spacer(Modifier.height(16.dp + LocalRellenoInferior.current))
    }
    if (guardando) DialogoTexto("Guardar preset", "Nombre", "", { guardando = false }) { nombre ->
        val n = nombre.trim().take(40)
        rep.cambiarAudio { it.copy(presetsUsuario = it.presetsUsuario.filter { p -> p.nombre != n } + PresetUsuario(n, it.bandas, it.preampDb), preset = "★$n") }
        guardando = false
    }
}

/** Modo sencillo: Graves, Medios y Agudos. Cada deslizador mueve a la vez todas las bandas de su zona. */
@Composable
private fun EcualizadorSencillo(a: AjustesAudio, rep: ReproductorViewModel) {
    val zonas = listOf(
        Triple("Graves", "Bajos y bombo", 0..250),
        Triple("Medios", "Voces e instrumentos", 251..2500),
        Triple("Agudos", "Brillo y platillos", 2501..20000),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(14.dp)) {
        zonas.forEach { (titulo, detalle, rango) ->
            val indices = a.bandas.indices.filter { a.bandas[it].hz in rango }
            val media = if (indices.isEmpty()) 0f else indices.map { a.bandas[it].db }.average().toFloat()
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(titulo, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec) }
                    Text(textoDb(media), fontSize = 14.sp, color = if (media != 0f) Paleta.Primario else Paleta.TextoSec, fontWeight = FontWeight.SemiBold)
                }
                Deslizador(
                    media, { v ->
                        val nuevo = (v * 2).roundToInt() / 2f
                        rep.cambiarAudio { s ->
                            val delta = nuevo - media
                            s.conBandas(s.bandas.mapIndexed { i, b -> if (i in indices) b.copy(db = (b.db + delta).coerceIn(-PresetsEq.MAX_DB, PresetsEq.MAX_DB)) else b })
                        }
                    },
                    valueRange = -12f..12f, colors = colorDeslizador(), enabled = indices.isNotEmpty(),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { rep.cambiarAudio { it.copy(bandas = PresetsEq.bandasBase(), preset = PresetsEq.PLANO) } }) { Text("Restablecer", color = Paleta.Secundario) }
        }
    }
}

/** Curva de respuesta en frecuencia (20 Hz – 20 kHz, ±15 dB) calculada con los mismos filtros que suenan. */
@Composable
private fun CurvaRespuesta(bandas: List<BandaParam>, activo: Boolean) {
    val puntos = remember(bandas) { (0..119).map { i -> val f = 20.0 * Math.pow(1000.0, i / 119.0); Dsp.respuestaDb(bandas, f).toFloat() } }
    val color by androidx.compose.animation.animateColorAsState(if (activo) Paleta.Primario else Paleta.TextoSec, Animacion.ECUALIZADOR.spec(tween(ms(240))), label = "curva")
    val rejilla = Paleta.Borde
    val textoMax = PresetsEq.MAX_DB
    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(130.dp).semantics { contentDescription = "Curva de respuesta del ecualizador" }) {
            val y = { db: Float -> size.height * (0.5f - (db.coerceIn(-textoMax, textoMax) / (2 * textoMax))) }
            for (db in listOf(-10f, 0f, 10f)) drawLine(rejilla, Offset(0f, y(db)), Offset(size.width, y(db)), if (db == 0f) 2.dp.toPx() else 1.dp.toPx())
            for (f in listOf(100.0, 1000.0, 10000.0)) { val x = (ln(f / 20.0) / ln(1000.0)).toFloat() * size.width; drawLine(rejilla, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
            val ruta = Path()
            puntos.forEachIndexed { i, db -> val x = i / 119f * size.width; if (i == 0) ruta.moveTo(x, y(db)) else ruta.lineTo(x, y(db)) }
            drawPath(ruta, color, style = Stroke(3.dp.toPx()))
            if (activo) bandas.forEach { b ->
                val x = (ln(b.hz / 20.0) / ln(1000.0)).toFloat().coerceIn(0f, 1f) * size.width
                drawCircle(color, 4.dp.toPx(), Offset(x, y(Dsp.respuestaDb(bandas, b.hz.toDouble()).toFloat())))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("20 Hz", fontSize = 10.sp, color = Paleta.TextoSec)
            Spacer(Modifier.weight(1f))
            Text("100 Hz · 1 kHz · 10 kHz", fontSize = 10.sp, color = Paleta.TextoSec)
            Spacer(Modifier.weight(1f))
            Text("20 kHz", fontSize = 10.sp, color = Paleta.TextoSec)
        }
    }
}

@Composable
private fun BandasGraficas(a: AjustesAudio, rep: ReproductorViewModel) {
    Row(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        a.bandas.forEachIndexed { i, b ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text("${if (b.db > 0.05f) "+" else ""}${b.db.roundToInt()}", fontSize = 11.sp, color = if (b.db != 0f) Paleta.Primario else Paleta.TextoSec)
                DeslizadorVertical(
                    b.db, -PresetsEq.MAX_DB..PresetsEq.MAX_DB,
                    { v -> rep.cambiarAudio { s -> s.conBandas(s.bandas.mapIndexed { k, x -> if (k == i) x.copy(db = (v * 2).roundToInt() / 2f) else x }) } },
                    Modifier.weight(1f).padding(vertical = 8.dp), "Banda de ${b.hz} hercios, ${"%.1f".format(b.db)} decibelios",
                )
                Text(textoHz(b.hz).removeSuffix(" Hz").removeSuffix(" kHz").let { if (b.hz >= 1000) it + "k" else it }, fontSize = 10.sp, color = Paleta.Texto)
            }
        }
    }
}

@Composable
private fun BandasParametricas(a: AjustesAudio, rep: ReproductorViewModel) {
    val anim = Animacion.ECUALIZADOR
    Column(Modifier.then(if (anim.activa) Modifier.animateContentSize(tween(ms(180))) else Modifier), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    a.bandas.forEachIndexed { i, b ->
        fun cambiar(nueva: BandaParam) = rep.cambiarAudio { s -> s.conBandas(s.bandas.mapIndexed { k, x -> if (k == i) nueva else x }) }
        var menuTipo by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Banda ${i + 1}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Box {
                    ChipMenu(b.tipo.etiqueta) { menuTipo = true }
                    Menu(menuTipo, { menuTipo = false }, shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
                        TipoBanda.entries.forEach { t -> OpcionMenu(t.etiqueta, t == b.tipo) { cambiar(b.copy(tipo = t)); menuTipo = false } }
                    }
                }
                IconButton(onClick = { rep.cambiarAudio { s -> s.conBandas(s.bandas.filterIndexed { k, _ -> k != i }) } }) { Icon(Iconos.Borrar, "Quitar la banda ${i + 1}", tint = Paleta.TextoSec) }
            }
            FilaValor("Frecuencia", textoHz(b.hz), ln(b.hz.toFloat()), ln(20f)..ln(20000f), { cambiar(b.copy(hz = exp(it).roundToInt().coerceIn(20, 20000))) })
            FilaValor("Ganancia", textoDb(b.db), b.db, -PresetsEq.MAX_DB..PresetsEq.MAX_DB, { cambiar(b.copy(db = (it * 2).roundToInt() / 2f)) })
            if (b.tipo == TipoBanda.PICO || true) FilaValor("Q (anchura)", "%.2f".format(b.q), b.q, 0.3f..10f, { cambiar(b.copy(q = (it * 20).roundToInt() / 20f)) })
        }
    }
    }
    if (a.bandas.size < PresetsEq.MAX_BANDAS) BotonContorno(
        onClick = { rep.cambiarAudio { s -> s.conBandas(s.bandas + BandaParam(1000)) } }, Modifier.fillMaxWidth(),
    ) { Icon(Iconos.Mas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Añadir banda (${a.bandas.size}/${PresetsEq.MAX_BANDAS})") }
}

@Composable
private fun FilaValor(titulo: String, valorTexto: String, valor: Float, rango: ClosedFloatingPointRange<Float>, alCambiar: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontSize = 13.sp, color = Paleta.TextoSec)
            Text(valorTexto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Deslizador(valor.coerceIn(rango.start, rango.endInclusive), alCambiar, valueRange = rango, colors = colorDeslizador())
    }
}

/** Efectos rápidos, al margen del ecualizador: refuerzo de graves, espacializador y crossfeed. */
@Composable
private fun TarjetaEfectos(a: AjustesAudio, rep: ReproductorViewModel) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(14.dp)) {
        Text("Efectos", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Funcionan aunque el ecualizador esté apagado y se guardan con cada salida si usas el ecualizador por salida.",
            fontSize = 12.sp, color = Paleta.TextoSec,
        )
        Spacer(Modifier.height(6.dp))
        FilaValor(
            "Refuerzo de graves", if (a.graves < 0.1f) "Apagado" else textoDb(a.graves),
            a.graves, 0f..Efectos.MAX_GRAVES,
            { v -> rep.cambiarAudio { it.copy(graves = if (v < 0.25f) 0f else (v * 2).roundToInt() / 2f) } },
        )
        FilaValor(
            "Espacio", if (a.espacio < 0.01f) "Como viene" else "${(a.espacio * 100).roundToInt()} %",
            a.espacio, 0f..1f,
            { v -> rep.cambiarAudio { it.copy(espacio = if (v < 0.03f) 0f else (v * 20).roundToInt() / 20f) } },
        )
        FilaInterruptorSimple(
            "Crossfeed", "Para auriculares: pasa algo de cada lado al otro, como con altavoces. Cansa menos el oído", a.crossfeed,
        ) { v -> rep.cambiarAudio { it.copy(crossfeed = v) } }
        if (a.mono && (a.espacio > 0f || a.crossfeed)) {
            Text("Con «Mono» activado, el espacio y el crossfeed no tienen efecto.", fontSize = 12.sp, color = Paleta.TextoSec)
        }
    }
}

/** Preamplificación, balance, mono y limitador. */
@Composable
private fun AjustesExtra(a: AjustesAudio, rep: ReproductorViewModel) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(14.dp)) {
        Text("Ajustes de sonido", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        FilaValor("Preamplificación", textoDb(a.preampDb), a.preampDb, -12f..12f, { v -> rep.cambiarAudio { it.copy(preampDb = (v * 2).roundToInt() / 2f) } })
        FilaInterruptorSimple("Margen automático", "Baja solo el volumen lo que suban las bandas (ahora ${textoDb(a.preampEfectivoDb)}) para que no sature", a.preampAuto) { v -> rep.cambiarAudio { it.copy(preampAuto = v) } }
        val bal = a.balance
        FilaValor("Balance", if (bal == 0f) "Centro" else if (bal < 0) "Izquierda ${(-bal * 100).roundToInt()} %" else "Derecha ${(bal * 100).roundToInt()} %", bal, -1f..1f, { v ->
            rep.cambiarAudio { it.copy(balance = if (kotlin.math.abs(v) < 0.04f) 0f else (v * 50).roundToInt() / 50f) }
        })
        FilaInterruptorSimple("Mono", "Mezcla izquierda y derecha en un solo canal", a.mono) { v -> rep.cambiarAudio { it.copy(mono = v) } }
        FilaInterruptorSimple("Limitador suave", "Evita los chasquidos si algún pico pasa de 0 dBFS", a.limitador) { v -> rep.cambiarAudio { it.copy(limitador = v) } }
    }
}

@Composable
private fun FilaInterruptorSimple(titulo: String, detalle: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(titulo, fontSize = 15.sp); Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec) }
        Spacer(Modifier.width(8.dp))
        Switch(valor, alCambiar, colors = coloresInterruptor())
    }
}

/**
 * Ganancias que se dibujan: con un preset (no «Personalizado», que es el que se fija al arrastrar a mano),
 * cada banda viaja suavemente a su nuevo valor en ~220 ms; al arrastrar, el valor es el real al instante.
 */
@Composable
private fun bandasAnimadas(bandas: List<BandaParam>, preset: String): List<BandaParam> {
    val suave = Animacion.ECUALIZADOR.activa && preset != PresetsEq.PERSONALIZADO
    return bandas.mapIndexed { i, b ->
        key(i) {
            val db by androidx.compose.animation.core.animateFloatAsState(b.db, if (suave) tween(ms(220)) else androidx.compose.animation.core.snap(), label = "banda")
            if (db == b.db) b else b.copy(db = db)
        }
    }
}
