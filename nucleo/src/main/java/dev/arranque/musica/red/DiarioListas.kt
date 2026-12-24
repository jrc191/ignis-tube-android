package dev.arranque.musica.red

import kotlinx.serialization.Serializable

/** Una canción dentro de una lista (o de las favoritas): cuándo se puso o se quitó por última vez. */
@Serializable
data class AnotacionCancion(val cancion: CancionMando, val cuando: Long, val quitada: Boolean = false)

/**
 * Una lista tal como la conocen todos los aparatos. `uid` es el mismo en todos. Cada cosa lleva su hora: el nombre (`nombradaMs`), el
 * orden (`ordenadaMs`, con el de los `canciones`), cada canción y el borrado (`borradaMs`, 0 = existe).
 */
@Serializable
data class AnotacionLista(
    val uid: String, val nombre: String, val descripcion: String = "", val nombradaMs: Long, val ordenadaMs: Long, val borradaMs: Long = 0, val canciones: List<AnotacionCancion> = emptyList(),
    /** El id que tiene en quien la manda: con él reconoce la tele las que ya había copiado. */
    val idAlli: Long = 0,
) {
    /** Lo último que se le hizo, sin contar el borrado. */
    private val tocadaMs: Long get() = maxOf(nombradaMs, ordenadaMs, canciones.maxOfOrNull { it.cuando } ?: 0)
    /** Borrarla gana a lo de antes; seguir usándola después de borrarla en otro sitio la recupera. */
    val existe: Boolean get() = borradaMs == 0L || tocadaMs > borradaMs
    val puestas: List<CancionMando> get() = canciones.filter { !it.quitada }.map { it.cancion }
}

/** Lo que hay ahora en un aparato: una lista con sus canciones en orden. */
class ListaActual(val uid: String, val nombre: String, val descripcion: String, val canciones: List<CancionMando>, val id: Long = 0)

/**
 * El diario de las listas y las favoritas de un aparato, con la hora de cada cambio. Dos diarios se funden sin perder nada: de cada
 * cosa vale lo último que se hizo, en el aparato que fuera, y el resultado es el mismo en los dos y en cualquier orden.
 */
@Serializable
data class DiarioListas(val listas: List<AnotacionLista> = emptyList(), val favoritas: List<AnotacionCancion> = emptyList()) {
    /** Cambia solo si cambia algo que se comparte. */
    val rev: String get() = Integer.toHexString(copy(listas = listas.map { it.copy(idAlli = 0) }.sortedBy { it.uid }, favoritas = favoritas.sortedBy { it.cancion.id }).hashCode())

    /**
     * Apunta lo que ha cambiado aquí desde la última vez comparándolo con lo que hay `ahora`. Las canciones que en este aparato no se
     * pueden oír (un archivo que solo está en otro) también tienen que venir: si faltan, es que se han quitado.
     */
    fun apuntar(actuales: List<ListaActual>, favoritasActuales: List<CancionMando>, ahora: Long): DiarioListas {
        val hay = actuales.associateBy { it.uid }
        val conocidas = listas.map { l ->
            val a = hay[l.uid]
            when {
                a == null -> if (l.existe) l.copy(borradaMs = ahora) else l
                else -> {
                    val canciones = apuntar(l.canciones, a.canciones, ahora)
                    val renombrada = a.nombre != l.nombre || a.descripcion != l.descripcion
                    val antes = l.puestas.map { it.id }.filter { id -> a.canciones.any { it.id == id } }
                    val despues = a.canciones.map { it.id }.filter { it in antes }
                    l.copy(
                        nombre = a.nombre, descripcion = a.descripcion, nombradaMs = if (renombrada) ahora else l.nombradaMs,
                        ordenadaMs = if (antes != despues) ahora else l.ordenadaMs, canciones = canciones, idAlli = a.id,
                        // Existe aquí: si constaba como borrada, es que se ha vuelto a crear.
                        borradaMs = if (l.existe) l.borradaMs else 0,
                    )
                }
            }
        }
        val vistas = listas.mapTo(HashSet()) { it.uid }
        val nuevas = actuales.filter { it.uid !in vistas }.map { a -> AnotacionLista(a.uid, a.nombre, a.descripcion, ahora, ahora, 0, a.canciones.map { AnotacionCancion(it, ahora) }, a.id) }
        return DiarioListas(conocidas + nuevas, apuntar(favoritas, favoritasActuales, ahora))
    }

    /** Las de la lista en su orden de ahora, con las quitadas donde estaban. */
    private fun apuntar(antes: List<AnotacionCancion>, hay: List<CancionMando>, ahora: Long): List<AnotacionCancion> {
        val porId = antes.associateBy { it.cancion.id }
        val ids = hay.mapTo(HashSet()) { it.id }
        val puestas = hay.map { c -> porId[c.id]?.let { if (it.quitada) AnotacionCancion(c, ahora) else it } ?: AnotacionCancion(c, ahora) }
        val faltan = antes.filter { it.cancion.id !in ids }.map { if (it.quitada) it else it.copy(cuando = ahora, quitada = true) }
        return colocar(puestas, faltan, antes)
    }

    /** Los dos diarios en uno. */
    fun fundir(otro: DiarioListas): DiarioListas {
        val suyas = otro.listas.associateBy { it.uid }
        val juntas = listas.map { l -> suyas[l.uid]?.let { fundir(l, it) } ?: l }
        val mias = listas.mapTo(HashSet()) { it.uid }
        return DiarioListas((juntas + otro.listas.filter { it.uid !in mias }).sortedBy { it.uid }, fundir(favoritas, otro.favoritas, favoritas.size >= otro.favoritas.size).sortedWith(compareBy({ it.cuando }, { it.cancion.id })))
    }

    private fun fundir(a: AnotacionLista, b: AnotacionLista): AnotacionLista {
        // A igual hora, una regla cualquiera pero la misma en los dos.
        val nombre = maxOf(a, b, compareBy({ it.nombradaMs }, { it.nombre }, { it.descripcion }))
        val orden = compareValuesBy(a, b, { it.ordenadaMs }, { it.canciones.size }, { l -> l.canciones.joinToString { it.cancion.id } }) >= 0
        return AnotacionLista(a.uid, nombre.nombre, nombre.descripcion, nombre.nombradaMs, maxOf(a.ordenadaMs, b.ordenadaMs), maxOf(a.borradaMs, b.borradaMs), fundir(a.canciones, b.canciones, orden), a.idAlli)
    }

    /** De cada canción, lo último. El orden es el de `a` si `mandaA`; las que solo están en el otro van donde iban allí. */
    private fun fundir(a: List<AnotacionCancion>, b: List<AnotacionCancion>, mandaA: Boolean): List<AnotacionCancion> {
        val (base, resto) = if (mandaA) a to b else b to a
        val otras = resto.associateBy { it.cancion.id }
        val enBase = base.mapTo(HashSet()) { it.cancion.id }
        val puestas = base.map { x -> otras[x.cancion.id]?.let { y -> maxOf(x, y, compareBy({ it.cuando }, { it.quitada })) } ?: x }
        return colocar(puestas, resto.filter { it.cancion.id !in enBase }, resto)
    }

    /** Mete cada una de `sueltas` detrás de la que tenía delante en `segun`, para que el orden no baile. */
    private fun colocar(puestas: List<AnotacionCancion>, sueltas: List<AnotacionCancion>, segun: List<AnotacionCancion>): List<AnotacionCancion> {
        if (sueltas.isEmpty()) return puestas
        val r = puestas.toMutableList()
        val anterior = HashMap<String, String?>()
        segun.forEachIndexed { i, x -> anterior[x.cancion.id] = segun.getOrNull(i - 1)?.cancion?.id }
        for (s in sueltas) {
            val delante = anterior[s.cancion.id]
            val i = if (delante == null) -1 else r.indexOfFirst { it.cancion.id == delante }
            if (delante != null && i < 0) r += s else r.add(i + 1, s)
        }
        return r
    }

    /**
     * La primera vez que se juntan dos aparatos: las listas de aquí que allí ya están (por el id que tenían, `copiadas`, o por llamarse
     * igual) pasan a ser la misma. Devuelve cada uid de aquí con el que le toca.
     */
    fun emparejar(otro: DiarioListas, copiadas: Map<Long, String> = emptyMap()): Map<String, String> {
        val mias = listas.filter { it.existe }
        val conocidas = listas.mapTo(HashSet()) { it.uid }
        val libres = otro.listas.filter { it.existe && it.uid !in conocidas }.toMutableList()
        val compartidas = otro.listas.mapTo(HashSet()) { it.uid }
        val r = HashMap<String, String>()
        for (l in libres.toList()) copiadas[l.idAlli]?.let { mia -> r[mia] = l.uid; libres -= l }
        for (m in mias) if (m.uid !in compartidas && m.uid !in r) libres.firstOrNull { it.nombre.trim().equals(m.nombre.trim(), ignoreCase = true) }?.let { r[m.uid] = it.uid; libres -= it }
        return r
    }

    /** El diario con otros uid. Lo que se empareja cuenta como de siempre: no pisa lo que haya cambiado en el otro aparato. */
    fun conUids(cambios: Map<String, String>): DiarioListas = if (cambios.isEmpty()) this else copy(
        listas = listas.map { l -> cambios[l.uid]?.let { u -> l.copy(uid = u, nombradaMs = 0, ordenadaMs = 0, canciones = l.canciones.map { it.copy(cuando = if (it.quitada) it.cuando else 1) }) } ?: l },
    )

    /** Olvida lo borrado y quitado hace mucho: a esas alturas ya lo saben todos. */
    fun podar(ahora: Long): DiarioListas {
        val limite = ahora - RECUERDO_MS
        return DiarioListas(
            listas.filter { it.existe || it.borradaMs > limite }.map { l -> l.copy(canciones = l.canciones.filter { !it.quitada || it.cuando > limite }) }, favoritas.filter { !it.quitada || it.cuando > limite },
        )
    }

    companion object {
        /** Un aparato que no se encienda en este tiempo podría devolver algo que se borró. */
        const val RECUERDO_MS = 180L * 24 * 3_600_000
        const val RUTA = "/v1/sincronizar/listas"
    }
}

/** El diario como lo guarda cada aparato. `ids`: el id aquí de cada lista. `unidoCon`: el móvil con el que ya se juntaron por primera vez. */
@Serializable
data class DiarioGuardado(val diario: DiarioListas = DiarioListas(), val ids: Map<String, Long> = emptyMap(), val unidoCon: String? = null)
