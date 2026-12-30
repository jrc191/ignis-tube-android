package dev.arranque.musica.widget

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import dev.arranque.musica.R
import dev.arranque.musica.presentation.MusicaActivity
import dev.arranque.musica.tube.Aperturas

/**
 * Los accesos que salen al mantener pulsado el icono de la app. Se ponen desde el código y no en un XML porque ahí habría que
 * escribir el paquete, y la de prueba tiene otro.
 */
object AccesosDelIcono {
    fun poner(contexto: Context) {
        val gestor = contexto.getSystemService(ShortcutManager::class.java) ?: return
        val accesos = Aperturas.Acceso.entries.mapIndexed { i, a ->
            ShortcutInfo.Builder(contexto, a.name).setShortLabel(a.etiqueta).setRank(i)
                .setIcon(Icon.createWithResource(contexto, icono(a)))
                .setIntent(Intent(contexto, MusicaActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(Aperturas.EXTRA_ACCESO, a.name))
                .build()
        }
        // El lanzador limita cuántas veces se cambian: si ya están, no se tocan.
        try {
            if (gestor.dynamicShortcuts.sortedBy { it.rank }.map { it.id to it.shortLabel?.toString() } != accesos.map { it.id to it.shortLabel?.toString() }) gestor.dynamicShortcuts = accesos
        } catch (_: IllegalStateException) {
            // El móvil está bloqueado o el lanzador no los admite.
        } catch (_: IllegalArgumentException) {}
    }

    private fun icono(a: Aperturas.Acceso) = when (a) {
        Aperturas.Acceso.SEGUIR -> R.drawable.acceso_seguir
        Aperturas.Acceso.MIX -> R.drawable.acceso_mix
        Aperturas.Acceso.FAVORITAS -> R.drawable.acceso_favoritas
        Aperturas.Acceso.BUSCAR -> R.drawable.acceso_buscar
    }
}
