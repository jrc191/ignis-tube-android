package dev.arranque.musica.tube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.compartir.EstadoCompartir
import dev.arranque.musica.compartir.MandoTeles
import dev.arranque.musica.domain.Cancion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.TipoOrden
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ignis Tube: «Reproducir en la tele». Con una tele elegida, lo que se pide al reproductor del móvil (reproducir una
 * lista, pausa, siguiente, anterior, buscar) se manda a la tele y el móvil se queda callado. Solo en el móvil.
 */
object EnTele {
    private val _tele = MutableStateFlow<String?>(null)
    /** Id de la tele en la que suena, o null si suena en el móvil. */
    val tele: StateFlow<String?> = _tele.asStateFlow()

    /** Pasa lo que suena a la tele (cola, canción y posición) y pausa el móvil. */
    fun conectar(tele: String, motor: ReproductorControl) {
        motor.refrescarPosicion()
        val e = motor.estado.value
        if (e.cola.isNotEmpty() && e.indice >= 0) {
            MandoTeles.ordenar(tele, TipoOrden.REPRODUCIR, e.cola.map(CancionMando::de), e.indice, e.posicionMs)
            ultimaLista = e.cola
            if (!e.reproduciendo) MandoTeles.ordenar(tele, TipoOrden.PAUSAR)
        }
        if (e.reproduciendo) motor.alternar()
        _tele.value = tele
    }

    /** Lo que se ponga desde ahora en el móvil suena en `tele`; lo que ya suena allí sigue como está. */
    fun manejar(tele: String) { _tele.value = tele }

    /** El móvil vuelve a sonar por su cuenta, sin tocar lo que suena en el otro aparato. */
    fun soltar() { _tele.value = null }

    /** Vuelve al móvil: pausa la tele y sigue aquí, en la canción y el punto por donde iba allí. */
    fun volver(motor: ReproductorControl) {
        val t = _tele.value ?: return
        _tele.value = null
        MandoTeles.ordenar(t, TipoOrden.PAUSAR)
        val e = MandoTeles.teles.value[t]?.estado ?: return
        val cola = motor.estado.value.cola
        val i = cola.indexOfFirst { it.id == e.cancion?.id }
        val enLista = ultimaLista.indexOfFirst { it.id == e.cancion?.id }
        when {
            i >= 0 -> motor.saltarA(i)
            // Desde el móvil se puso otra lista en la tele: sigue esa.
            enLista >= 0 -> motor.reproducir(ultimaLista, enLista)
            else -> return
        }
        motor.buscar(e.posicionMs)
        if (!motor.estado.value.reproduciendo) motor.alternar()
    }

    /**
     * Sigue en el móvil lo que suena en una tele aunque se pusiera desde ella: su cola (la que mandó la tele), en la
     * misma canción y el mismo punto, y pausa la tele. Las de YouTube suenan desde YouTube; las del móvil, desde su
     * biblioteca. false si la que suena no se puede oír aquí (entonces la tele sigue sonando).
     */
    fun traer(tele: String, motor: ReproductorControl, biblioteca: List<Cancion>): Boolean {
        val t = MandoTeles.teles.value[tele] ?: return false
        val porId = biblioteca.associateBy { it.id }
        fun aquí(m: CancionMando): Cancion? = if (m.videoId == null) porId[m.id] else m.aDominio(null)
        val i = t.estado.indiceCola
        val (fuente, suena) = if (i in t.cola.indices && t.cola[i].id == t.estado.cancion?.id) t.cola to i else listOfNotNull(t.estado.cancion) to 0
        val lista = ArrayList<Cancion>(fuente.size)
        var indice = -1
        fuente.forEachIndexed { n, m -> aquí(m)?.let { if (n == suena) indice = lista.size; lista += it } }
        if (indice < 0) return false
        MandoTeles.ordenar(tele, TipoOrden.PAUSAR)
        if (_tele.value == tele) _tele.value = null
        motor.reproducir(lista, indice)
        if (t.estado.posicionMs > 0) motor.buscar(t.estado.posicionMs)
        return true
    }

    /** Lo último que se mandó a sonar en la tele desde el móvil (para seguirlo aquí al volver). */
    private var ultimaLista: List<Cancion> = emptyList()

    // Desvíos desde el reproductor del móvil: true si se mandó a la tele (y el móvil no debe hacer nada).
    fun reproducir(lista: List<Cancion>, indice: Int): Boolean =
        mandar(TipoOrden.REPRODUCIR, lista.map(CancionMando::de), indice).also { if (it) ultimaLista = lista }
    fun orden(tipo: TipoOrden, ms: Long = 0): Boolean = mandar(tipo, ms = ms)
    fun anadir(c: Cancion, tras: Boolean): Boolean {
        val t = _tele.value?.takeIf { EstadoCompartir.estado.value.activo } ?: return false
        MandoTeles.ordenar(t, dev.arranque.musica.red.OrdenRed(0, TipoOrden.ANADIR.name, listOf(CancionMando.de(c)), valor = if (tras) 1 else 0))
        return true
    }

    private fun mandar(tipo: TipoOrden, canciones: List<CancionMando> = emptyList(), indice: Int = 0, ms: Long = 0): Boolean {
        val t = _tele.value ?: return false
        // Si el móvil dejó de compartir, la tele ya no puede oírle: vuelve a sonar aquí.
        if (!EstadoCompartir.estado.value.activo) { _tele.value = null; return false }
        MandoTeles.ordenar(t, tipo, canciones, indice, ms)
        return true
    }
}

/**
 * Encima del mini reproductor del móvil: si hay una tele conectada, «Reproducir en <tele>»; si ya suena en ella, lo que
 * suena allí con sus controles y «Volver al móvil». Lo que se puso desde la propia tele (con su mando) también sale, con
 * sus controles, aunque el móvil no lo mandara; eso no cambia lo que suena en el móvil.
 */
@Composable
fun BarraTele(motor: ReproductorControl) {
    val elegida by EnTele.tele.collectAsState()
    // Las teles avisan cada pocos segundos: se mira cuáles siguen vivas cada 3 s.
    val vivas by produceState(MandoTeles.vivas()) { while (true) { value = MandoTeles.vivas(); delay(3_000) } }
    val suena by motor.estado.collectAsState()
    val teles by MandoTeles.teles.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    val t = elegida
    // Una tele viva con algo puesto desde ella: se enseña si suena, o si está en pausa y el móvil no suena.
    val desdeLaTele = if (t != null) null else vivas.firstNotNullOfOrNull { v ->
        teles[v.estado.tele]?.estado?.takeIf { it.cancion != null && (it.reproduciendo || !suena.reproduciendo) }
    }
    if (t != null || desdeLaTele != null) {
        val tele = if (t != null) teles[t]?.estado else desdeLaTele
        var abierta by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        if (abierta && tele != null) HojaAparato(tele.tele) { abierta = false }
        // Las órdenes van a la tele elegida desde el móvil o, si no, a la que tiene algo puesto.
        fun ordenar(tipo: TipoOrden) {
            if (t != null) EnTele.orden(tipo) else desdeLaTele?.let { MandoTeles.ordenar(it.tele, tipo) }
        }
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.ContenedorPrimario).clickable(onClickLabel = "Abrir el mando") { abierta = true }.padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // La portada: la de YouTube o la de la canción del móvil (la tele solo manda la uri de las de YouTube).
            val uri = tele?.uri ?: tele?.cancion?.let { c -> suena.cola.firstOrNull { it.id == c.id }?.uri }
            if (uri != null) Portada(uri, 40.dp, lado = 120, esquina = 8.dp)
            else Icon(iconoAparato(tele), null, Modifier.size(28.dp), tint = Paleta.Primario)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("En ${tele?.nombre ?: "el otro aparato"}", fontSize = 11.sp, color = Paleta.Primario, fontWeight = FontWeight.Bold)
                Text(tele?.cancion?.titulo ?: "Conectando…", fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { ordenar(TipoOrden.ANTERIOR) }) { Icon(Iconos.Anterior, "Anterior") }
            IconButton(onClick = { ordenar(TipoOrden.ALTERNAR) }) { Icon(if (tele?.reproduciendo == true) Iconos.Pausa else Iconos.Reproducir, "Reproducir o pausar") }
            IconButton(onClick = { ordenar(TipoOrden.SIGUIENTE) }) { Icon(Iconos.Siguiente, "Siguiente") }
            // «Móvil»: lo mandado desde aquí se sigue con lo que ya tenía el móvil; lo puesto desde la tele, con su cola.
            if (t != null) TextButton(onClick = { EnTele.volver(motor) }) { Text("Móvil", fontSize = 13.sp) }
            else if (desdeLaTele != null) TextButton(onClick = {
                ambito.launch {
                    val biblioteca = dev.arranque.musica.presentation.ContenedorMusica.obtener(ctx).biblioteca.canciones.first()
                    if (!EnTele.traer(desdeLaTele.tele, motor, biblioteca))
                        android.widget.Toast.makeText(ctx, "Lo que suena en ${desdeLaTele.nombre} no se puede oír en el móvil", android.widget.Toast.LENGTH_SHORT).show()
                }
            }) { Text("Móvil", fontSize = 13.sp) }
        }
    } else if (vivas.isNotEmpty() && suena.cola.isNotEmpty()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
            vivas.forEach { v ->
                Row(
                    Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(Paleta.Superficie).clickable { EnTele.conectar(v.estado.tele, motor) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(iconoAparato(v.estado), null, Modifier.size(18.dp), tint = Paleta.Primario)
                    Spacer(Modifier.width(6.dp))
                    Text("Reproducir en ${v.estado.nombre}", fontSize = 13.sp)
                }
            }
        }
    }
}
