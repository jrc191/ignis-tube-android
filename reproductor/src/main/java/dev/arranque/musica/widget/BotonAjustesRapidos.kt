package dev.arranque.musica.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.presentation.MusicaActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** El botón de los ajustes rápidos: pausa o sigue la música, también con la app cerrada, y dice qué suena. */
class BotonAjustesRapidos : TileService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mirando: Job? = null

    override fun onStartListening() {
        mirando?.cancel()
        mirando = ambito.launch {
            pintar(null, false)
            // Mirar no enciende el motor: si la app está cerrada, se espera por si se abre con el panel delante.
            var motor = MotorMusica.existente()
            while (motor == null) { delay(500); motor = MotorMusica.existente() }
            motor.estado.map { it.actual?.let { c -> "${c.titulo} · ${c.artista}" } to it.reproduciendo }.distinctUntilChanged().collect { (que, suena) -> pintar(que, suena) }
        }
    }

    override fun onStopListening() { mirando?.cancel(); mirando = null }
    override fun onDestroy() { ambito.cancel(); super.onDestroy() }

    override fun onClick() {
        val motor = MotorMusica.existente()
        if (motor != null && motor.estado.value.cola.isNotEmpty()) { motor.alternar(); return }
        if (!MotorMusica.hayColaGuardada(this)) { abrir(); return }
        Ajustes.iniciar(this)
        ContenedorMusica.obtener(this)
        MotorMusica.obtener(this).let { m -> m.conLaCola { if (!m.estado.value.reproduciendo) m.alternar() } }
    }

    private fun pintar(que: String?, suena: Boolean) {
        val t = qsTile ?: return
        t.state = if (suena) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val nombre = applicationInfo.loadLabel(packageManager)
        // En Android 10 y posteriores hay una segunda línea; antes, lo que suena va en la única que hay.
        if (Build.VERSION.SDK_INT >= 29) { t.label = nombre; t.subtitle = que ?: "En pausa" } else t.label = que ?: nombre
        t.contentDescription = if (suena) "$nombre: pausar $que" else "$nombre: seguir escuchando"
        t.updateTile()
    }

    /** Sin nada que seguir: se abre la app para elegir qué poner. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun abrir() {
        val i = Intent(this, MusicaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}
