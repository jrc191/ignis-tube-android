package dev.arranque.musica.trabajo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.arranque.musica.presentation.Actualizaciones
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.MusicaActivity
import java.util.concurrent.TimeUnit

/** Con la app cerrada o en segundo plano, mira si hay versión nueva y la avisa con una notificación (una vez por versión). */
class AvisoVersiones(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        Ajustes.iniciar(c)
        if (!Ajustes.avisarVersiones || Actualizaciones.enPantalla) return Result.success()
        val n = try { Actualizaciones.buscar(c) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return Result.retry() }
        if (n == null || n.id == Ajustes.versionOmitida || n.id == Ajustes.versionAvisada) return Result.success()
        if (avisar(c, n)) Ajustes.fijarVersionAvisada(n.id)
        return Result.success()
    }

    private fun avisar(c: Context, n: Actualizaciones.Nueva): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val gestor = c.getSystemService(NotificationManager::class.java) ?: return false
        gestor.createNotificationChannel(NotificationChannel(CANAL, "Versiones nuevas", NotificationManager.IMPORTANCE_DEFAULT))
        // Al pulsarla se abre la app con las novedades y el botón de instalar.
        val abrir = Intent(c, MusicaActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA, true)
        val pendiente = PendingIntent.getActivity(c, ID, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        gestor.notify(
            ID,
            NotificationCompat.Builder(c, CANAL).setSmallIcon(dev.arranque.musica.R.drawable.ic_notificacion)
                .setContentTitle("Actualización de Ignis Tube").setContentText("${n.texto}. Toca para instalarla")
                .setAutoCancel(true).setContentIntent(pendiente).build(),
        )
        return true
    }

    companion object {
        /** La actividad se abre desde la notificación: enseñar la versión nueva. */
        const val EXTRA = "dev.arranque.musica.ACTUALIZACION"
        private const val CANAL = "versiones"
        private const val TRABAJO = "aviso_versiones"
        private const val ID = 0x1615

        /** Activa o quita la comprobación en segundo plano. En la tele no: allí avisa el diálogo al volver a la app. */
        fun programar(contexto: Context, activo: Boolean) {
            val wm = WorkManager.getInstance(contexto)
            if (!activo || dev.arranque.musica.tele.Tele.activa) { wm.cancelUniqueWork(TRABAJO); return }
            val horas = if (contexto.packageName.endsWith(".prueba")) 2L else 12L
            val peticion = PeriodicWorkRequestBuilder<AvisoVersiones>(horas, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            wm.enqueueUniquePeriodicWork(TRABAJO, ExistingPeriodicWorkPolicy.KEEP, peticion)
        }
    }
}
