package dev.arranque.musica.tele.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.tele.red.EstadoMovil
import dev.arranque.musica.tele.red.Movil
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Ajustes de la tele: el móvil emparejado y el sonido. El ecualizador fino se ajusta en el móvil. */
@Composable
fun PantallaAjustesTele(nav: Navegacion) {
    val emparejado by Movil.emparejado.collectAsState()
    val estado by Movil.estado.collectAsState()
    val sincronizando by Movil.sincronizando.collectAsState()
    val canciones by Movil.canciones.collectAsState()
    val audio by nav.motor.audio.collectAsState()
    val ambito = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 32.dp)) {
        Text("Ajustes", color = ColoresTele.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold)

        Rotulo("MÓVIL")
        val e = emparejado
        if (e == null) {
            Text("Ninguno emparejado. Ve a Biblioteca para conectar con tu móvil.", color = ColoresTele.TextoSec, fontSize = 18.sp)
        } else {
            Text(e.nombre, color = ColoresTele.Texto, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("${e.host}:${e.puerto} · ${canciones.size} canciones", color = ColoresTele.TextoSec, fontSize = 16.sp)
            Text(
                when (val s = estado) {
                    is EstadoMovil.Conectado -> "Sincronizado a las " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.sincronizadoMs))
                    EstadoMovil.Conectando -> "Conectando…"
                    is EstadoMovil.SinRespuesta -> s.mensaje
                    EstadoMovil.SinPermiso -> "El móvil ya no reconoce esta tele: vuelve a emparejar desde Biblioteca."
                    EstadoMovil.SinEmparejar -> ""
                },
                color = ColoresTele.TextoSec, fontSize = 16.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BotonTele(if (sincronizando) "Sincronizando…" else "Sincronizar ahora", principal = true) { ambito.launch { Movil.sincronizar() } }
                BotonTele("Olvidar este móvil") { Movil.olvidar() }
            }
        }

        Rotulo("FUNDIDO ENTRE CANCIONES")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(0, 3, 6, 10).forEach { s ->
                BotonTele(if (s == 0) "Sin fundido" else "$s s", principal = audio.fundidoSeg == s) {
                    nav.motor.actualizarAudio { it.copy(fundidoSeg = s) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Las transiciones que elijas en el móvil (editor de mezcla) también suenan aquí.",
            color = ColoresTele.TextoSec, fontSize = 15.sp,
        )

        Rotulo("PRIVACIDAD")
        Text(
            "La tele habla con tu móvil solo en la red de casa, con el código de emparejamiento. YouTube Music se usa sin cuenta. Ignis Tube no envía datos tuyos a nadie.",
            color = ColoresTele.TextoSec, fontSize = 15.sp,
        )
    }
}
