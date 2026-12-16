package dev.arranque.musica.tele.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.tele.red.BuscadorMoviles
import dev.arranque.musica.tele.red.ErrorMovil
import dev.arranque.musica.tele.red.Movil
import dev.arranque.musica.tele.red.MovilVisto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** El móvil elegido para emparejar: el visto por NSD o el escrito a mano. */
private data class Destino(val nombre: String, val host: String, val puerto: Int)

/**
 * Emparejar: se elige el móvil (los que se ven en la red o por su IP) y se escribe el código de 6 cifras que enseña
 * Ignis Tube en el móvil (Ajustes → Compartir con la tele).
 */
@Composable
fun PantallaConectar(volverAEmparejar: Boolean) {
    val ctx = LocalContext.current
    // Su propio buscador: la pantalla puede aparecer antes de que AppTele haya visto ningún móvil.
    val buscador = remember { BuscadorMoviles(ctx) }
    androidx.compose.runtime.DisposableEffect(buscador) { buscador.empezar(); onDispose { buscador.parar() } }
    val vistos by buscador.vistos.collectAsState()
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
                Movil.emparejar(d.host, d.puerto, codigo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErrorMovil) {
                error = if (e.sinPermiso) "Código incorrecto. Mira el que aparece ahora en el móvil." else e.message
            } catch (e: Exception) {
                error = e.message ?: "No se pudo conectar con el móvil."
            } finally {
                emparejando = false
                codigo = ""
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 56.dp, vertical = 40.dp)) {
        Text(if (volverAEmparejar) "Vuelve a emparejar con tu móvil" else "Conecta con tu móvil", color = ColoresTele.Texto, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (volverAEmparejar) "El móvil ya no reconoce esta tele. Empareja otra vez con el código que enseña."
            else "En el móvil, abre Ignis Tube → Ajustes → Compartir con la tele. Los dos tienen que estar en la misma red Wi-Fi.",
            color = ColoresTele.TextoSec, fontSize = 18.sp,
        )
        Spacer(Modifier.height(28.dp))
        val d = destino
        if (d == null) {
            Text("MÓVILES EN TU RED", color = ColoresTele.TextoSec, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (vistos.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = ColoresTele.Primario)
                Spacer(Modifier.width(16.dp))
                Text("Buscando… Si no aparece, escribe la dirección que enseña el móvil.", color = ColoresTele.TextoSec, fontSize = 17.sp)
            }
            vistos.forEach { v -> FilaMovil(v) { destino = Destino(v.nombre, v.host, v.puerto); error = null } }
            Spacer(Modifier.height(28.dp))
            Text("O POR SU DIRECCIÓN", color = ColoresTele.TextoSec, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CampoTele(direccion, { direccion = it }, "192.168.1.20:47321", KeyboardType.Uri, Modifier.widthIn(max = 420.dp))
                Spacer(Modifier.width(16.dp))
                BotonTele("Siguiente") {
                    val leida = ClienteRed.leerDireccion(direccion)
                    if (leida == null) error = "Esa dirección no parece válida."
                    else { destino = Destino(leida.first, leida.first, leida.second); error = null }
                }
            }
        } else {
            Text("Código de ${d.nombre}", color = ColoresTele.Texto, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CampoTele(codigo, { codigo = ClienteRed.limpiarCodigo(it) }, "6 cifras", KeyboardType.NumberPassword, Modifier.widthIn(max = 260.dp))
                Spacer(Modifier.width(16.dp))
                if (emparejando) CircularProgressIndicator(color = ColoresTele.Primario)
                else {
                    BotonTele("Emparejar", principal = true) { emparejar(d) }
                    Spacer(Modifier.width(12.dp))
                    BotonTele("Otro móvil") { destino = null; codigo = ""; error = null }
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(16.dp))
            Text(it, color = ColoresTele.Primario, fontSize = 17.sp)
        }
    }
}

@Composable
private fun FilaMovil(v: MovilVisto, alPulsar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(vertical = 4.dp).enfocable(RoundedCornerShape(14.dp), ColoresTele.Superficie, alPulsar).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start,
    ) {
        Icon(Icons.Filled.Phone, null, tint = ColoresTele.Primario)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(v.nombre, color = ColoresTele.Texto, fontSize = 19.sp)
            Text("${v.host}:${v.puerto}" + if (!ClienteRed.compatible(v.version)) " · otra versión de Ignis" else "", color = ColoresTele.TextoSec, fontSize = 14.sp)
        }
    }
}

@Composable
fun CampoTele(valor: String, alCambiar: (String) -> Unit, pista: String, teclado: KeyboardType, modifier: Modifier = Modifier) {
    OutlinedTextField(
        valor, alCambiar, modifier, singleLine = true,
        placeholder = { Text(pista, color = ColoresTele.TextoSec) },
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, color = ColoresTele.Texto),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ColoresTele.Foco, unfocusedBorderColor = ColoresTele.Elevada,
            focusedContainerColor = ColoresTele.Superficie, unfocusedContainerColor = ColoresTele.Superficie,
            cursorColor = ColoresTele.Primario,
        ),
        shape = RoundedCornerShape(12.dp),
    )
}
