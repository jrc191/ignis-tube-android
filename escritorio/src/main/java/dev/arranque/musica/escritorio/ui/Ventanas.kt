package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import dev.arranque.musica.domain.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import javax.swing.JFileChooser

/** Una ventana sobre la app, con el fondo del estilo. */
@Composable
fun Ventana(titulo: String, alCerrar: () -> Unit, ancho: Dp = 440.dp, contenido: @Composable ColumnScope.() -> Unit) = Dialog(alCerrar, DialogProperties(usePlatformDefaultWidth = false)) {
    val forma = RoundedCornerShape(Formas.panel)
    Column(Modifier.width(ancho).clip(forma).background(Paleta.Elevada).then(if (esCristal) Modifier.border(1.dp, Paleta.Borde, forma) else Modifier).padding(22.dp)) {
        Text(titulo, fontFamily = Formas.titulo, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        contenido()
    }
}

@Composable
private fun Botones(si: String, habilitado: Boolean = true, alCerrar: () -> Unit, hacer: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
    Boton("Cancelar", alPulsar = alCerrar); Boton(si, principal = true, habilitado = habilitado) { hacer(); alCerrar() }
}

@Composable
fun VentanaTexto(titulo: String, ayuda: String, inicial: String, grande: Boolean = false, alCerrar: () -> Unit, alGuardar: (String) -> Unit) {
    var t by remember { mutableStateOf(inicial) }
    Ventana(titulo, alCerrar, if (grande) 560.dp else 440.dp) {
        Campo(t, { t = it }, ayuda, Modifier.fillMaxWidth(), alto = if (grande) 320.dp else 44.dp, unaLinea = !grande) { if (t.isNotBlank()) { alGuardar(t); alCerrar() } }
        Botones("Guardar", t.isNotBlank(), alCerrar) { alGuardar(t) }
    }
}

@Composable
fun VentanaConfirmar(titulo: String, detalle: String, si: String, alCerrar: () -> Unit, hacer: () -> Unit) = Ventana(titulo, alCerrar) { Text(detalle, color = Paleta.TextoSec); Botones(si, alCerrar = alCerrar, hacer = hacer) }

/** «Añadir a una lista»: las que hay o una nueva. */
@Composable
fun VentanaListas(canciones: List<Cancion>, alCerrar: () -> Unit) {
    val app = LocalApp.current
    val listas by app.biblioteca.listas.collectAsState()
    var nueva by remember { mutableStateOf("") }
    fun crear() { val n = nueva.trim(); if (n.isEmpty()) return; app.ambito.launch { app.biblioteca.crearLista(n, canciones); app.avisar("Guardada en «$n»") }; alCerrar() }
    Ventana("Añadir a una lista", alCerrar) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Campo(nueva, { nueva = it }, "Lista nueva", Modifier.weight(1f), Iconos.Mas, alEntrar = ::crear); Boton("Crear", Modifier.height(44.dp), principal = true, habilitado = nueva.isNotBlank(), alPulsar = ::crear) }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            items(listas, key = { it.id }) { l ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.fila)).clickable { app.ambito.launch { val n = app.biblioteca.anadirALista(l.id, canciones); app.avisar(if (n == 0) "Ya estaba en «${l.nombre}»" else "Añadida${if (n == 1) "" else "s"} a «${l.nombre}»") }; alCerrar() }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Miniatura(l.portadaUri, 40.dp); Spacer(Modifier.width(12.dp)); Column { Text(l.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(canciones(l.canciones), fontSize = 12.sp, color = Paleta.TextoSec) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) { Boton("Cancelar", alPulsar = alCerrar) }
    }
}

/** El selector de carpetas del sistema; null si se cancela. */
fun elegirCarpeta(): String? {
    val c = JFileChooser(System.getProperty("user.home") + java.io.File.separator + "Music").apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Elige la carpeta de tu música" }
    return if (c.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) c.selectedFile?.path else null
}
