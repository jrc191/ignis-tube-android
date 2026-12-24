package dev.arranque.musica.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiarioListasTest {
    private fun c(id: String) = CancionMando(id, "Título $id", "Artista", videoId = id)
    private fun lista(uid: String, nombre: String, vararg ids: String, id: Long = 0) = ListaActual(uid, nombre, "", ids.map(::c), id)
    private fun DiarioListas.ids(uid: String) = listas.first { it.uid == uid }.puestas.joinToString("") { it.id }
    private fun DiarioListas.con(ahora: Long, vararg l: ListaActual, favs: String = "") = apuntar(l.toList(), favs.map { c("$it") }, ahora)

    private val base = DiarioListas().con(100, lista("u", "Gym", "a", "b", "c", "d"), favs = "a")

    /** Se funden en los dos sentidos y el resultado es el mismo. */
    private fun juntos(x: DiarioListas, y: DiarioListas): DiarioListas {
        val r = x.fundir(y)
        assertEquals(r.rev, y.fundir(x).rev)
        assertEquals(r.rev, r.fundir(y).rev)
        return r
    }

    @Test fun cambiosEnLosDosSinPerderNinguno() {
        val movil = base.con(200, lista("u", "Gym", "a", "b", "c", "d", "e"), favs = "ab")
        val pc = base.con(210, lista("u", "Gimnasio", "a", "x", "c", "d"), favs = "a")
        val r = juntos(movil, pc)
        assertEquals("axcde", r.ids("u"))
        assertEquals("Gimnasio", r.listas.single().nombre)
        assertEquals(setOf("a", "b"), r.favoritas.filter { !it.quitada }.map { it.cancion.id }.toSet())
    }

    @Test fun quitarSeQuedaQuitado() {
        val r = juntos(base.con(200, lista("u", "Gym", "a", "c", "d")), base)
        assertEquals("acd", r.ids("u"))
        assertTrue(r.favoritas.single().quitada)
    }

    @Test fun volverAPonerGanaAHaberlaQuitadoAntes() {
        val quitada = base.con(200, lista("u", "Gym", "a", "c", "d"))
        val puesta = quitada.con(300, lista("u", "Gym", "a", "c", "d", "b"))
        assertEquals("acdb", juntos(puesta, quitada).ids("u"))
    }

    @Test fun elOrdenDelUltimoQueLaOrdeno() {
        val movil = base.con(200, lista("u", "Gym", "d", "c", "b", "a"))
        val pc = base.con(150, lista("u", "Gym", "b", "a", "c", "d"))
        assertEquals("dcba", juntos(movil, pc).ids("u"))
    }

    @Test fun borrarYSeguirUsandola() {
        val borrada = base.con(200)
        assertFalse(juntos(borrada, base).listas.single().existe)
        assertTrue(juntos(borrada, base.con(300, lista("u", "Gym", "a", "b", "c", "d", "e"))).listas.single().existe)
    }

    @Test fun sinCambiosNoCambiaLaRevision() = assertEquals(base.rev, base.con(999, lista("u", "Gym", "a", "b", "c", "d", id = 7), favs = "a").rev)

    @Test fun laPrimeraVezSeJuntanLasQueSonLaMisma() {
        val movil = DiarioListas().con(100, lista("m1", "Gym", "a", "b", id = 4), lista("m2", "Coche", "z", id = 5))
        val tele = DiarioListas().con(500, lista("t1", "Gym vieja", "a", id = 1), lista("t2", "coche ", "y", id = 2), lista("t3", "Solo tele", "q", id = 3))
        val cambios = tele.emparejar(movil, copiadas = mapOf(4L to "t1"))
        assertEquals(mapOf("t1" to "m1", "t2" to "m2"), cambios)
        val r = juntos(tele.conUids(cambios), movil)
        assertEquals("Gym", r.listas.first { it.uid == "m1" }.nombre)
        assertEquals(setOf('z', 'y'), r.ids("m2").toSet())
        assertEquals(3, r.listas.size)
    }

    /** Muchos cambios al azar en tres aparatos que se sincronizan a ratos: al final, los tres tienen lo mismo. */
    @Test fun alAzarAcabanIguales() = repeat(300) { semilla ->
        val azar = kotlin.random.Random(semilla)
        val d = Array(3) { base }
        var hora = 1_000L
        fun sincronizar(i: Int) { val r = d[0].fundir(d[i]); d[0] = r; d[i] = d[i].fundir(r); assertEquals("semilla $semilla", r.rev, d[i].rev) }
        repeat(40) {
            hora += azar.nextLong(0, 3)
            val i = azar.nextInt(3)
            if (i > 0 && azar.nextInt(3) == 0) { sincronizar(i); return@repeat }
            val l = d[i].listas.filter { it.existe }.map { x ->
                val ids = x.puestas.map { it.id }.toMutableList()
                when (azar.nextInt(5)) { 0 -> ids += "n${azar.nextInt(8)}"; 1 -> if (ids.isNotEmpty()) ids.removeAt(azar.nextInt(ids.size)); 2 -> ids.shuffle(azar); 3 -> ids.add(0, "p${azar.nextInt(4)}") }
                lista(x.uid, if (azar.nextInt(6) == 0) "Nombre ${azar.nextInt(4)}" else x.nombre, *ids.distinct().toTypedArray())
            }.toMutableList()
            if (azar.nextInt(8) == 0) l += lista("l$i-${azar.nextInt(3)}-$hora", "Nueva") else if (azar.nextInt(8) == 0 && l.isNotEmpty()) l.removeAt(azar.nextInt(l.size))
            d[i] = d[i].con(hora, *l.toTypedArray(), favs = "abcd".filter { azar.nextBoolean() })
        }
        repeat(2) { sincronizar(1); sincronizar(2) }
        assertEquals(1, d.map { it.rev }.toSet().size)
    }

    @Test fun seOlvidaLoBorradoHaceMucho() {
        val r = base.con(200).podar(200 + DiarioListas.RECUERDO_MS + 1)
        assertTrue(r.listas.isEmpty() && r.favoritas.isEmpty())
    }
}
