package dev.arranque.musica.domain

/** Casos de uso: cada uno hace una cosa y solo depende de las interfaces del dominio. */
class SincronizarBiblioteca(private val biblioteca: BibliotecaRepositorio) {
    suspend operator fun invoke() = biblioteca.sincronizar()
}

class CargarLetra(private val biblioteca: BibliotecaRepositorio) {
    suspend operator fun invoke(c: Cancion): Letra? = biblioteca.letraDe(c)
}

class ReproducirCanciones(private val reproductor: ReproductorControl) {
    operator fun invoke(canciones: List<Cancion>, indice: Int) {
        if (canciones.isNotEmpty()) reproductor.reproducir(canciones, indice.coerceIn(0, canciones.lastIndex))
    }
}

class GestionarListas(private val listas: ListasRepositorio) {
    suspend fun crear(nombre: String): Long? = nombre.trim().take(80).takeIf { it.isNotEmpty() }?.let { listas.crear(it) }
    suspend fun renombrar(id: Long, nombre: String) { nombre.trim().take(80).takeIf { it.isNotEmpty() }?.let { listas.renombrar(id, it) } }
    suspend fun eliminar(id: Long) = listas.eliminar(id)
    suspend fun editar(id: Long, nombre: String, descripcion: String) {
        nombre.trim().take(80).takeIf { it.isNotEmpty() }?.let { listas.editar(id, it, descripcion.trim().take(300)) }
    }
    suspend fun fijarPortada(id: Long, imagenUri: String?) = listas.fijarPortada(id, imagenUri)
    suspend fun fijarPortadaCancion(id: Long, cancionId: String?) = listas.fijarPortadaCancion(id, cancionId)
    /** Deja la canción solo en las listas indicadas (añade a las nuevas y quita de las desmarcadas). */
    suspend fun fijarPertenencia(cancionId: String, actuales: Set<Long>, deseadas: Set<Long>) {
        for (l in deseadas - actuales) listas.anadir(l, cancionId)
        for (l in actuales - deseadas) listas.quitar(l, cancionId)
    }
    suspend fun quitar(listaId: Long, cancionId: String) = listas.quitar(listaId, cancionId)
    suspend fun mover(listaId: Long, desde: Int, hasta: Int) = listas.mover(listaId, desde, hasta)
}

class BuscarLetraEnLinea(private val biblioteca: BibliotecaRepositorio, private val servicio: LetrasEnLinea) {
    /** Busca y guarda la letra. Devuelve true si se encontró. */
    suspend operator fun invoke(c: Cancion): Boolean {
        val texto = servicio.buscar(c) ?: return false
        biblioteca.guardarLetra(c, texto)
        return true
    }
}

class GuardarLetraPropia(private val biblioteca: BibliotecaRepositorio) {
    suspend operator fun invoke(c: Cancion, texto: String) = biblioteca.guardarLetra(c, texto.take(100_000))
}

/**
 * Mezcla de una lista (propia o automática), al día con lo que tiene ahora: lo guardado (también lo colocado a mano en
 * el editor) sin las que ya no están, y las nuevas donde mejor encajan. Si no hay nada guardado, o si más de la mitad
 * es nuevo (los mixes automáticos cambian cada día), se ordena entera por tonalidad y tempo. Solo analiza las canciones
 * que aún no lo están, y guarda el resultado si cambió.
 */
class MezclaDeLista(private val mezclas: MezclasRepositorio, private val analisis: AnalisisRepositorio) {
    /**
     * `clave` sale de [ClaveMezcla]. `progreso(hechas, total)` se llama mientras se analiza. `rehacer` descarta lo
     * guardado y ordena de nuevo.
     */
    suspend operator fun invoke(clave: String, canciones: List<Cancion>, rehacer: Boolean = false, progreso: (Int, Int) -> Unit = { _, _ -> }): List<Cancion> {
        val unicas = canciones.distinctBy { it.id }
        if (unicas.size < 2) return unicas
        val porId = unicas.associateBy { it.id }
        val guardada = (if (rehacer) emptyList() else mezclas.mezclaDe(clave).mapNotNull { porId[it] }.distinctBy { it.id })
            .takeIf { it.size >= 2 && it.size * 2 >= unicas.size }.orEmpty()
        val nuevas = unicas.filter { c -> guardada.none { it.id == c.id } }
        if (nuevas.isEmpty() && guardada.isNotEmpty()) return guardada
        val datos = HashMap<String, AnalisisCancion>()
        unicas.forEachIndexed { i, c ->
            progreso(i, unicas.size)
            datos[c.id] = analisis.analizar(c)
        }
        val orden = if (guardada.isEmpty()) OrdenMezcla.ordenar(null, unicas, datos) else OrdenMezcla.insertar(guardada, nuevas, datos)
        mezclas.guardarMezcla(clave, orden.map { it.id })
        return orden
    }
}

/**
 * Reordena lo que queda de la cola para mezclar como un DJ: analiza cada canción (solo la primera vez; luego se lee lo
 * guardado) y las ordena por tonalidad y tempo. Lo que suena no se toca ni se interrumpe, y se quita el aleatorio.
 */
class OrdenarParaMezclar(private val reproductor: ReproductorControl, private val analisis: AnalisisRepositorio) {
    /** `datos`: lo analizado de cada canción; `conDatos`: cuántas tienen tempo o tonalidad. */
    class Resultado(val canciones: Int, val conDatos: Int, val datos: Map<String, AnalisisCancion>)

    /** `progreso(hechas, total)` se llama mientras se analiza. */
    suspend operator fun invoke(progreso: (Int, Int) -> Unit): Resultado {
        val antes = reproductor.estado.value
        val porAnalizar = (listOfNotNull(antes.actual) + antes.cola.drop(antes.indice + 1)).distinctBy { it.id }
        val datos = HashMap<String, AnalisisCancion>()
        porAnalizar.forEachIndexed { i, c ->
            progreso(i, porAnalizar.size)
            datos[c.id] = analisis.analizar(c)
        }
        reproductor.aleatorio(false)
        reproductor.fijarMezclaAutomatica(true)
        // Mientras se analizaba pudo pasar de canción o cambiar la cola: se ordena lo que hay ahora.
        val ahora = reproductor.estado.value
        if (ahora.indice < 0) return Resultado(0, 0, datos)
        val base = ahora.indice + 1
        val orden = OrdenMezcla.ordenar(ahora.actual, ahora.cola.drop(base), datos)
        orden.forEachIndexed { k, c ->
            val destino = base + k
            val cola = reproductor.estado.value.cola
            val desde = (destino until cola.size).firstOrNull { cola[it].id == c.id } ?: return@forEachIndexed
            if (desde != destino) reproductor.moverEnCola(desde, destino)
        }
        return Resultado(orden.size, orden.count { datos[it.id]?.let { a -> a.bpm != null || a.camelot != null } == true }, datos)
    }
}
