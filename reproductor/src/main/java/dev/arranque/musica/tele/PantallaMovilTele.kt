package dev.arranque.musica.tele

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.FilaInterruptor
import dev.arranque.musica.presentation.filoTarjeta
import dev.arranque.musica.presentation.BibliotecaViewModel
import dev.arranque.musica.presentation.BotonTonal
import dev.arranque.musica.presentation.CampoTexto
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.red.ClienteRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** El móvil elegido para emparejar: el visto por NSD o el escrito a mano. */
private data class Destino(val nombre: String, val host: String, val puerto: Int)

/**
 * Ignis Tube TV, «Tu móvil» (en lugar de las carpetas del móvil): emparejar con el código que enseña Ignis Tube en el
 * móvil, ver cómo va la conexión, sincronizar u olvidarlo. Con los mismos colores y piezas que el resto de la app.
 */
@Composable
fun PantallaMovilTele(bib: BibliotecaViewModel) {
    val emparejado by Tele.emparejado.collectAsState()
    val estado by Tele.estado.collectAsState()
    val escaneando by bib.escaneando.collectAsState()
    val canciones by bib.canciones.collectAsState()
    // Busca el móvil mientras esta pantalla está a la vista (y así se ve si cambió de IP).
    DisposableEffect(Unit) { Tele.buscador.empezar(); onDispose { Tele.buscador.parar() } }
    val vistos by Tele.buscador.vistos.collectAsState()
    LaunchedEffect(vistos) { if (Tele.relocalizar(vistos)) bib.sincronizar() }

    val e = emparejado
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(horizontal = 24.dp, vertical = 16.dp))) {
        if (e == null || estado == EstadoMovil.SinPermiso) {
            item { Emparejar(vistos.map { Destino(it.nombre, it.host, it.puerto) }, volverAEmparejar = e != null) { bib.sincronizar() } }
        } else {
            item {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Iconos.Biblioteca, null, Modifier.size(40.dp), tint = Paleta.Primario)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.nombre, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("${e.host}:${e.puerto} · ${canciones.size} canciones", color = Paleta.TextoSec, fontSize = 14.sp)
                            Text(textoEstado(estado), color = if (estado is EstadoMovil.SinRespuesta) Paleta.Error else Paleta.TextoSec, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { bib.sincronizar() }, enabled = !escaneando,
                            colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                        ) { Text(if (escaneando) "Sincronizando…" else "Sincronizar ahora", fontWeight = FontWeight.Bold) }
                        BotonTonal(onClick = { Tele.olvidar(); bib.sincronizar() }) { Text("Olvidar este móvil") }
                        if (escaneando) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
            if (Tele.enPc) item { MismasCanciones(bib) }
            item {
                Text(
                    "${if (Tele.enPc) "El PC" else "La tele"} usa la música, las letras y las mezclas del móvil. Las listas y las favoritas son las mismas en todos los aparatos: " +
                        "lo que cambies en uno aparece en los demás. Para eso, Ignis Tube del móvil tiene que estar compartiendo (Ajustes → Tele y PC).",
                    Modifier.padding(16.dp), color = Paleta.TextoSec, fontSize = 13.sp,
                )
            }
        }
    }
}

/** En el PC: tener en los dos los mismos archivos de música, no solo oír los del otro por la red. */
@Composable
private fun MismasCanciones(bib: BibliotecaViewModel) {
    val copia = remember { dev.arranque.musica.presentation.ContenedorMusica.existente()!!.copia }
    val e by copia.estado.collectAsState()
    val canciones by bib.canciones.collectAsState()
    val copiadas = remember(canciones) { canciones.count { it.carpeta == dev.arranque.musica.red.Copias.CARPETA } }
    val ambito = rememberCoroutineScope()
    var quitar by remember { mutableStateOf(false) }
    Spacer(Modifier.height(14.dp))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie).filoTarjeta(Paleta.Borde.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(vertical = 6.dp),
    ) {
        FilaInterruptor(
            Iconos.Descargar, "Las mismas canciones en los dos", "Copia en el PC la música que tienes en el móvil, para oírla aunque no esté. Las que ya tengas en los dos no se repiten",
            Ajustes.mismasCanciones,
        ) { Ajustes.fijarMismasCanciones(it); if (it) Tele.copiarMusica() else copia.parar() }
        if (Ajustes.mismasCanciones) FilaInterruptor(
            Iconos.Compartir, "También las de este PC en el móvil", "Se guardan en su carpeta de Música", Ajustes.copiarAlMovil,
        ) { Ajustes.fijarCopiarAlMovil(it); copia.parar(); Tele.copiarMusica() }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            if (e.copiando) {
                Text("Copiando ${(e.hechas + 1).coerceAtMost(e.total)} de ${e.total}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                e.cancion?.let { Text(it, color = Paleta.TextoSec, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (e.bytesTotal > 0) (e.bytes.toFloat() / e.bytesTotal).coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Paleta.Primario, trackColor = Paleta.Borde,
                )
                Text("${tamano(e.bytes)} de ${tamano(e.bytesTotal)} · se puede cerrar: sigue donde lo dejó", color = Paleta.TextoSec, fontSize = 12.sp)
            } else {
                e.error?.let { Text(it, color = Paleta.Error, fontSize = 14.sp) }
                if (e.alDia) Text("Todo al día: las mismas canciones en los dos", color = Paleta.TextoSec, fontSize = 14.sp)
                if (copiadas > 0) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$copiadas ${if (copiadas == 1) "canción copiada" else "canciones copiadas"} del móvil, en Música → ${dev.arranque.musica.red.Copias.EN_PC}", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 13.sp)
                    Spacer(Modifier.width(10.dp))
                    BotonTonal(onClick = { quitar = true }) { Text("Quitarlas del PC") }
                }
            }
        }
    }
    if (quitar) dev.arranque.musica.presentation.Dialogo(
        onDismissRequest = { quitar = false }, title = { Text("¿Quitar la música copiada?", fontWeight = FontWeight.Bold) },
        text = { Text("Se borran de este PC las $copiadas canciones que vinieron del móvil y se deja de copiar. En el móvil no cambia nada.") },
        confirmButton = {
            androidx.compose.material3.TextButton({ quitar = false; Ajustes.fijarMismasCanciones(false); ambito.launch { Tele.quitarCopias(); bib.sincronizar() } }) { Text("Quitarlas", color = Paleta.Error, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { androidx.compose.material3.TextButton({ quitar = false }) { Text("Cancelar", color = Paleta.TextoSec) } },
    )
}

private fun tamano(b: Long) = String.format(java.util.Locale.forLanguageTag("es"), if (b >= 1e9) "%.1f GB" else "%.0f MB", if (b >= 1e9) b / 1e9 else b / 1e6)

private fun textoEstado(e: EstadoMovil): String = when (e) {
    is EstadoMovil.Conectado -> "Conectado · sincronizado a las " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(e.sincronizadoMs))
    EstadoMovil.Conectando -> "Conectando…"
    is EstadoMovil.SinRespuesta -> e.mensaje
    EstadoMovil.SinPermiso -> "El móvil ya no reconoce ${if (Tele.enPc) "este PC" else "esta tele"}: vuelve a emparejar."
    EstadoMovil.SinEmparejar -> ""
}

@Composable
private fun Emparejar(vistos: List<Destino>, volverAEmparejar: Boolean, alEmparejar: () -> Unit) {
    var destino by remember { mutableStateOf<Destino?>(null) }
    var direccion by remember { mutableStateOf("") }
    var codigo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var emparejando by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()

    fun emparejar(d: Destino) {
        if (!ClienteRed.codigoCompleto(codigo)) { error = "El código tiene 6 cifras."; return }
        emparejando = true
        error = null
        ambito.launch {
            try {
                Tele.emparejar(d.host, d.puerto, codigo)
                alEmparejar()
            } catch (x: CancellationException) {
                throw x
            } catch (x: ErrorMovil) {
                error = if (x.sinPermiso) "Código incorrecto. Escribe el que aparece ahora en el móvil." else x.message
            } catch (x: Exception) {
                error = x.message ?: "No se pudo conectar con el móvil."
            } finally {
                emparejando = false
                codigo = ""
            }
        }
    }

    Column(Modifier.widthIn(max = 720.dp)) {
        Text(if (volverAEmparejar) "Vuelve a emparejar con tu móvil" else "Conecta con tu móvil", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            if (volverAEmparejar) "El móvil ya no reconoce ${if (Tele.enPc) "este PC" else "esta tele"}. Empareja otra vez con el código que enseña."
            else "En el móvil, abre Ignis Tube → Ajustes → Tele y PC. El móvil y ${if (Tele.enPc) "el PC" else "la tele"} tienen que estar en la misma red Wi-Fi.",
            color = Paleta.TextoSec, fontSize = 15.sp,
        )
        Spacer(Modifier.height(18.dp))
        val d = destino
        if (d == null) {
            Tarjeta {
                Text("MÓVILES EN TU RED", color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (vistos.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Buscando… Si no aparece, escribe la dirección que enseña el móvil debajo del código.", color = Paleta.TextoSec, fontSize = 14.sp)
                }
                vistos.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { destino = v; error = null }.padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Iconos.Biblioteca, null, tint = Paleta.Primario)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(v.nombre, fontSize = 16.sp)
                            Text("${v.host}:${v.puerto}", color = Paleta.TextoSec, fontSize = 13.sp)
                        }
                        Icon(Iconos.Chevron, null, tint = Paleta.TextoSec)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Tarjeta {
                Text("O POR SU DIRECCIÓN", color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CampoTexto(
                        direccion, { direccion = it }, Modifier.weight(1f), singleLine = true,
                        placeholder = { Text("192.168.1.20:47321") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    Spacer(Modifier.width(12.dp))
                    BotonTonal(onClick = {
                        val leida = ClienteRed.leerDireccion(direccion)
                        if (leida == null) error = "Esa dirección no parece válida."
                        else { destino = Destino(leida.first, leida.first, leida.second); error = null }
                    }) { Text("Siguiente") }
                }
            }
        } else {
            Tarjeta {
                Text("Código que enseña ${d.nombre}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CampoTexto(
                        codigo, { codigo = ClienteRed.limpiarCodigo(it) }, Modifier.width(220.dp), singleLine = true,
                        placeholder = { Text("6 cifras") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                    Spacer(Modifier.width(12.dp))
                    if (emparejando) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else {
                        Button(
                            onClick = { emparejar(d) },
                            colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                        ) { Text("Emparejar", fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(10.dp))
                        BotonTonal(onClick = { destino = null; codigo = ""; error = null }) { Text("Otro móvil") }
                    }
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Paleta.Error, fontSize = 14.sp)
        }
    }
}

@Composable
private fun Tarjeta(contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie)
            .filoTarjeta(Paleta.Borde.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(18.dp),
        content = contenido,
    )
}
