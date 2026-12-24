package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.red.AparatoRed
import dev.arranque.musica.red.ReproductorConectado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

/** Lo que usan las pantallas para manejar la música, sin las pantallas: el reproductor conectado a la sesión del PC. */
class MandoDePrueba(ambito: CoroutineScope, motor: MotorEscritorio, private val sync: SincroniaMovil) {
    val rep = ReproductorConectado(motor, sync, ambito)
    val estado get() = rep.estado
    val otro = sync.vista.map { v -> v?.sesion?.let { s -> if (s.activo == null || s.activo == sync.yo) null else s.de(s.activo) } }.stateIn(ambito, SharingStarted.Eagerly, null)
    val volumen get() = rep.otro?.estado?.volumen
    fun elegir(a: AparatoRed): Boolean = runBlocking { sync.pasar(a.id) }
    fun anadir(c: Cancion) = rep.anadirALaCola(c, true)
}
