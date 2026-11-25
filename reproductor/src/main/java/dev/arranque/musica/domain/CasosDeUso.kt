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
