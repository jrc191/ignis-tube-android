package dev.arranque.musica.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.CampoRegla
import dev.arranque.musica.domain.ListaPorReglas
import dev.arranque.musica.domain.OrdenReglas
import dev.arranque.musica.domain.Regla
import dev.arranque.musica.domain.ValorCampo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Crear o cambiar una lista por reglas: nombre, condiciones, orden y límite, con las canciones que salen según se escribe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorReglas(inicial: ListaPorReglas?, bib: BibliotecaViewModel, alCerrar: () -> Unit) {
    val id = remember { inicial?.id ?: java.util.UUID.randomUUID().toString() }
    var nombre by remember { mutableStateOf(inicial?.nombre.orEmpty()) }
    var reglas by remember { mutableStateOf(inicial?.reglas ?: listOf(Regla(CampoRegla.GENERO))) }
    var todas by remember { mutableStateOf(inicial?.todas ?: true) }
    var orden by remember { mutableStateOf(inicial?.orden ?: OrdenReglas.MAS_ESCUCHADAS) }
    var limite by remember { mutableStateOf(inicial?.limite ?: 0) }
    val lista = ListaPorReglas(id, nombre.trim(), reglas, todas, orden, limite)
    val materia by bib.materiaReglas.collectAsState()
    val salen by produceState<List<dev.arranque.musica.domain.Cancion>?>(null, materia, reglas, todas, orden, limite) {
        delay(150)
        value = materia?.let { m -> withContext(Dispatchers.Default) { m.rellenar(lista) } }
    }
    val generos = remember(materia) {
        materia?.canciones.orEmpty().map { it.genero.trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key }
    }
    val completa = reglas.any { !it.incompleta }
    fun guardar() { bib.guardarReglas(lista.copy(reglas = reglas.filterNot { it.incompleta })); alCerrar() }

    Ventana(
        if (inicial == null) "Lista por reglas" else "Editar reglas", alCerrar, "Se rellena sola con lo que cumple tus condiciones",
        botones = {
            TextButton(onClick = alCerrar) { Text("Cancelar") }
            TextButton(onClick = ::guardar, enabled = nombre.isNotBlank() && completa) { Text("Guardar", fontWeight = FontWeight.Bold) }
        },
    ) {
        CampoTexto(nombre, { nombre = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
        Rotulo("Condiciones")
        if (reglas.size > 1) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipFiltro("Todas", todas) { todas = true }
            ChipFiltro("Alguna", !todas) { todas = false }
        }
        reglas.forEachIndexed { i, r ->
            FilaRegla(r, generos, { nueva -> reglas = reglas.toMutableList().also { it[i] = nueva } }) { reglas = reglas.filterIndexed { n, _ -> n != i } }
            Spacer(Modifier.height(8.dp))
        }
        TextButton(onClick = { reglas = reglas + Regla(CampoRegla.entries.firstOrNull { c -> reglas.none { it.campo == c } } ?: CampoRegla.ARTISTA) }) {
            Icon(Iconos.Mas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Añadir condición")
        }
        Rotulo("Orden")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { OrdenReglas.entries.forEach { o -> ChipFiltro(o.etiqueta, orden == o) { orden = o } } }
        Rotulo("Como mucho")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0, 25, 50, 100, 200).forEach { n -> ChipFiltro(if (n == 0) "Sin límite" else "$n canciones", limite == n) { limite = n } } }
        val l = salen
        Text(
            when {
                !completa -> "Completa una condición para ver qué sale"
                l == null -> "Buscando…"
                l.isEmpty() -> "Ahora mismo no sale ninguna"
                else -> "Salen ${l.size}: ${l.take(3).joinToString(", ") { it.titulo }}${if (l.size > 3) "…" else ""}"
            },
            Modifier.padding(top = 16.dp), fontSize = 13.sp, lineHeight = 18.sp, color = Paleta.TextoSec,
        )
    }
}

@Composable
private fun Rotulo(t: String) = Text(t, Modifier.padding(top = 16.dp, bottom = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec)

/** Una condición: en qué se fija, cómo compara y con qué. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilaRegla(r: Regla, generos: List<String>, alCambiar: (Regla) -> Unit, alQuitar: () -> Unit) {
    val forma = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(Paleta.Texto.copy(alpha = 0.06f)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Cambiar en qué se fija") { menu = true }.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.campo.etiqueta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Iconos.Abajo, null, Modifier.padding(start = 4.dp).size(18.dp), tint = Paleta.TextoSec)
                }
                Menu(menu, { menu = false }) {
                    CampoRegla.entries.forEach { c ->
                        // Al pasar a otro de la misma clase se conserva lo escrito.
                        DropdownMenuItem(text = { Text(c.etiqueta) }, onClick = { menu = false; if (c != r.campo) alCambiar(Regla(c, r.si, if (c.valor == r.campo.valor) r.valor else "")) })
                    }
                }
            }
            IconButton(onClick = alQuitar) { Icon(Iconos.Cerrar, "Quitar la condición «${r.texto}»", Modifier.size(18.dp), tint = Paleta.TextoSec) }
        }
        FlowRow(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipFiltro(r.campo.si.replaceFirstChar { it.uppercase() }, r.si) { alCambiar(r.copy(si = true)) }
            ChipFiltro(r.campo.no.replaceFirstChar { it.uppercase() }, !r.si) { alCambiar(r.copy(si = false)) }
        }
        when (r.campo.valor) {
            ValorCampo.NINGUNO -> Unit
            ValorCampo.TEXTO -> {
                CampoTexto(r.valor, { alCambiar(r.copy(valor = it.take(80))) }, Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp), placeholder = { Text("Escribe aquí") }, singleLine = true)
                if (r.campo == CampoRegla.GENERO && r.valor.isBlank() && generos.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    generos.forEach { g -> ChipFiltro(g, false) { alCambiar(r.copy(valor = g)) } }
                }
            }
            ValorCampo.NUMERO -> Row(Modifier.padding(top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CampoTexto(
                    r.valor, { t -> alCambiar(r.copy(valor = t.filter(Char::isDigit).take(5))) }, Modifier.width(120.dp), singleLine = true,
                    placeholder = { Text(if (r.campo == CampoRegla.ANIO) "2010" else "30") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (r.campo.unidad.isNotEmpty()) Text(r.campo.unidad, Modifier.padding(start = 10.dp), fontSize = 14.sp, color = Paleta.TextoSec)
            }
        }
    }
}
