package dev.arranque.musica.tele

import android.content.Context
import android.os.Build
import android.widget.Toast
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escritorio.red.Conexion
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.tube.Aparatos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.IOException

/** El PC en la sesión de todos los aparatos: une [SincroniaMovil] con lo que leen las pantallas ([Aparatos]) y con la biblioteca. */
internal object MandoTele : Aparatos.Via {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var enlace: SincroniaMovil

    override val yo: String get() = enlace.yo
    override fun ordenar(para: String, orden: OrdenRed) = enlace.ordenar(para, orden)
    override suspend fun pasar(a: String): Boolean = try { enlace.pasar(a) } catch (_: IOException) { false }
    override fun ver(c: CancionMando): Cancion? = resolver(c)
    override fun transferibles(canciones: List<Cancion>): List<Cancion> = enlace.transferibles(canciones)

    /** Las que no son de YouTube pueden ser de este PC (el móvil devuelve su propia cola) o del móvil. */
    private fun resolver(c: CancionMando): Cancion? = (if (c.videoId == null) Aparatos.biblioteca[c.id] else null) ?: c.aDominio(Tele.emparejado.value?.base)

    fun iniciar(contexto: Context) {
        if (::enlace.isInitialized) return
        val app = contexto.applicationContext
        enlace = SincroniaMovil(ambito, app.getSharedPreferences("pc_sesion", Context.MODE_PRIVATE), Tele.emparejado, MotorMusica.obtener(app).pc, Build.MODEL, { e -> Tele.relocalizar(listOf(MovilVisto("", e.id, e.nombre, e.host, e.puerto, 1))) }, ::resolver,
            { c -> c.carpeta == dev.arranque.musica.red.Copias.CARPETA || ContenedorMusica.existente()?.copia?.enElMovil?.contains(c.id) == true })
        ambito.launch { enlace.vista.collect { v -> if (v == null) Aparatos.desconectar() else Aparatos.publicar(this@MandoTele, v.sesion) } }
        ambito.launch { enlace.avisos.collect { Toast.makeText(app, it, Toast.LENGTH_LONG).show() } }
        ambito.launch {
            enlace.conexion.collectLatest { c ->
                if (c != Conexion.CONECTADO) { if (c != Conexion.SIN_EMPAREJAR) { delay(6_000); Tele.perdido() }; return@collectLatest }
                // Su biblioteca al conectar y, después, de vez en cuando: si no ha cambiado, no baja nada.
                while (true) { ContenedorMusica.obtener(app).biblioteca.sincronizar(); delay(CADA_MS) }
            }
        }
        ambito.launch { ContenedorMusica.obtener(app).sincronia.seguir { enlace.centro.value?.let { c -> Tele.emparejado.value?.let { c.cliente to it.id } } } }
        enlace.iniciar()
    }

    private const val CADA_MS = 5 * 60_000L
}
