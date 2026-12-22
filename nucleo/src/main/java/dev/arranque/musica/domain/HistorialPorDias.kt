package dev.arranque.musica.domain

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Una escucha del historial: la canción, el día (desde 1970) y la hora en que sonó, y cuántas veces en esa hora. */
class EntradaHistorial(val cancion: Cancion, val dia: Long, val hora: Int, val veces: Int)

/** Un bloque del historial («Hoy», «Ayer», «Esta semana»…) con sus escuchas, de la más reciente a la más antigua. */
class GrupoHistorial(val titulo: String, val entradas: List<EntradaHistorial>)

/**
 * El historial de escucha agrupado por días, como en los reproductores de streaming. Sale del historial por días y
 * horas que ya se guarda para las estadísticas (no hay hora exacta: se agrupa por horas).
 */
object HistorialPorDias {
    const val MAX_ENTRADAS = 400

    fun agrupar(filas: List<FilaHistorial>, porId: Map<String, Cancion>, hoy: LocalDate = LocalDate.now()): List<GrupoHistorial> {
        val dHoy = hoy.toEpochDay()
        val entradas = filas.asSequence()
            .filter { it.veces > 0 }
            .sortedWith(compareByDescending<FilaHistorial> { it.dia }.thenByDescending { it.hora }.thenByDescending { it.ultima })
            .mapNotNull { f -> porId[f.cancionId]?.let { EntradaHistorial(it, f.dia, f.hora, f.veces) } }
            .take(MAX_ENTRADAS)
            .toList()
        val inicioSemana = hoy.with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val inicioMes = hoy.withDayOfMonth(1).toEpochDay()
        return entradas.groupBy { e ->
            when {
                e.dia >= dHoy -> "Hoy"
                e.dia == dHoy - 1 -> "Ayer"
                e.dia >= inicioSemana -> "Esta semana"
                e.dia >= inicioMes -> "Este mes"
                else -> "Antes"
            }
        }.map { (t, es) -> GrupoHistorial(t, es) }
    }

    /** Cuándo sonó, para la fila: «14 h» hoy y ayer, «lun · 14 h» esta semana, «9 mar · 14 h» antes. */
    fun cuando(e: EntradaHistorial, hoy: LocalDate = LocalDate.now()): String {
        val dia = LocalDate.ofEpochDay(e.dia)
        val es = Locale.forLanguageTag("es")
        val hora = "${e.hora} h"
        val dHoy = hoy.toEpochDay()
        return when {
            e.dia >= dHoy - 1 -> hora
            e.dia >= dHoy - 6 -> "${dia.dayOfWeek.getDisplayName(TextStyle.SHORT, es).trimEnd('.')} · $hora"
            dia.year == hoy.year -> "${dia.dayOfMonth} ${dia.month.getDisplayName(TextStyle.SHORT, es).trimEnd('.')} · $hora"
            else -> "${dia.dayOfMonth}/${dia.monthValue}/${dia.year % 100} · $hora"
        }
    }
}
