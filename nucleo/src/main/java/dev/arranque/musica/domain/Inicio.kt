package dev.arranque.musica.domain

/** Las partes de Inicio, en su orden. Se pueden quitar en Ajustes → Apariencia → Inicio y son las mismas en todos los estilos. */
enum class SeccionInicio(val titulo: String, val detalle: String, val grupo: FiltroInicio) {
    ACCESOS("Accesos rápidos", "Tus listas, mixes, álbumes y artistas más a mano", FiltroInicio.TU_MUSICA),
    SEGUIR("Seguir escuchando", "La última canción, por donde iba", FiltroInicio.TU_MUSICA),
    RECIENTES("Escuchado recientemente", "Las últimas canciones que has puesto", FiltroInicio.TU_MUSICA),
    MIXES("Mixes para ti", "De tus artistas y géneros, según lo que más escuchas", FiltroInicio.TU_MUSICA),
    ANIMOS("Según tu ánimo", "Con energía, para relajarte, de fiesta…, con tus artistas por delante", FiltroInicio.TU_MUSICA),
    NOVEDADES("Novedades de tus artistas", "Lo último de los artistas que sigues", FiltroInicio.DESCUBRIR),
    RADIOS("Radios para ti", "De los artistas que más escuchas", FiltroInicio.DESCUBRIR),
    LISTAS("Listas del momento", "Las que destaca YouTube Music", FiltroInicio.DESCUBRIR),
    PARECIDOS("Artistas para descubrir", "Radios de artistas parecidos a los tuyos", FiltroInicio.DESCUBRIR),
    ALBUMES("Añadido hace poco", "Los últimos álbumes de tu biblioteca", FiltroInicio.TU_MUSICA),
    CIFRAS("Tu música en cifras", "Cuánto escuchas y, en diciembre y enero, tu año en música", FiltroInicio.TU_MUSICA),
}

/** Qué parte de Inicio se ve: todo, solo lo propio o solo lo de YouTube Music. */
enum class FiltroInicio(val titulo: String) {
    TODO("Todo"), TU_MUSICA("Tu música"), DESCUBRIR("Descubrir");

    fun deja(s: SeccionInicio) = this == TODO || s.grupo == this
}

/** Un acceso rápido de Inicio. */
sealed interface AccesoInicio {
    data class DeMix(val mix: Mix) : AccesoInicio
    data class DeLista(val lista: ListaReproduccion) : AccesoInicio
    data class DeAlbum(val nombre: String, val uri: String) : AccesoInicio
    data class DeArtista(val nombre: String, val uri: String) : AccesoInicio
}

object AccesosInicio {
    /**
     * Los accesos rápidos: primero «Tus favoritas», y luego, por turnos, una lista propia, un álbum de lo último que ha
     * sonado y un artista de los más escuchados; si faltan, se completa con los demás mixes automáticos. Siempre un número
     * par (van de dos en dos), como mucho `max`.
     */
    fun elegir(automaticas: List<Mix>, listas: List<ListaReproduccion>, resumen: ResumenEscucha, todas: List<Cancion>, max: Int = 8): List<AccesoInicio> {
        val favoritas = automaticas.firstOrNull { it.clave == "auto:favoritas" }
        val deListas = listas.filter { it.canciones > 0 }.map { AccesoInicio.DeLista(it) }
        val enBiblioteca = todas.mapTo(HashSet()) { it.id }
        val deAlbumes = resumen.recientes.filter { it.albumConocido != null && it.id in enBiblioteca }.distinctBy { it.album }.map { AccesoInicio.DeAlbum(it.album, it.uri) }
        val deArtistas = resumen.topArtistas.mapNotNull { (nombre, _) -> todas.firstOrNull { it.tieneArtista(nombre) }?.let { AccesoInicio.DeArtista(nombre, it.uri) } }
        val salida = ArrayList<AccesoInicio>()
        favoritas?.let { salida += AccesoInicio.DeMix(it) }
        val turnos = listOf(deListas, deAlbumes, deArtistas)
        for (i in 0 until (turnos.maxOfOrNull { it.size } ?: 0)) for (t in turnos) t.getOrNull(i)?.let { salida += it }
        for (m in automaticas) if (m !== favoritas) salida += AccesoInicio.DeMix(m)
        val n = minOf(salida.size, max)
        return salida.take(n - n % 2)
    }
}
