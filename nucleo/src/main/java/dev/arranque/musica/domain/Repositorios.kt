package dev.arranque.musica.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Resultado de sincronizar una carpeta con la biblioteca. */
data class ResultadoEscaneo(val carpeta: String, val nuevas: Int, val quitadas: Int, val total: Int, val carpetaDisponible: Boolean)

interface BibliotecaRepositorio {
    val canciones: Flow<List<Cancion>>
    /** Si está activo, la biblioteca oculta los audios de menos de 30 s (notas de voz, tonos). */
    val ignorarCortas: StateFlow<Boolean>
    fun fijarIgnorarCortas(activo: Boolean)
    val carpetas: Flow<List<String>>
    val escaneando: StateFlow<Boolean>
    suspend fun anadirCarpeta(uri: String)
    suspend fun quitarCarpeta(uri: String)
    /** Reconcilia la biblioteca con lo que hay en las carpetas elegidas. */
    suspend fun sincronizar(): List<ResultadoEscaneo>
    suspend fun letraDe(cancion: Cancion): Letra?
    /**
     * Las canciones cuya letra guardada (en la app o en su `.lrc`) lleva `frase`, también las de YouTube Music que han sonado. Puede
     * dar varias listas: la primera, con lo que ya se sabe, y luego según se leen los archivos que faltan.
     */
    fun buscarEnLetras(frase: String): Flow<List<LetraEncontrada>>
    /** ¿Ya se buscó la letra de esta canción en línea? */
    suspend fun letraYaBuscada(cancionId: String): Boolean
    suspend fun marcarLetraBuscada(cancionId: String)
    /** Guarda una letra propia (texto plano o LRC) para la canción. */
    suspend fun guardarLetra(cancion: Cancion, texto: String)
    /** Momento (ms de época) de la última sincronización completa; 0 si nunca. */
    val ultimoEscaneo: StateFlow<Long>
    /** Fuerza releer las etiquetas de todos los ficheros en la próxima sincronización. */
    suspend fun forzarAnalisis()
    /** Quita de la biblioteca las canciones cuyo fichero ya no se puede abrir. Devuelve cuántas quitó. */
    suspend fun limpiarFaltantes(): Int
    /** Vacía la biblioteca (no toca los ficheros ni las carpetas elegidas). */
    suspend fun limpiarBiblioteca()
    /**
     * Corrige las etiquetas que se ven en la app (no modifica el archivo de audio). `null` deja ese campo como está.
     * Sobrevive a los reescaneos.
     */
    suspend fun guardarEtiquetas(ids: List<String>, titulo: String?, artista: String?, album: String?)
    /** Quita las correcciones y vuelve a mostrar lo que dice el archivo. */
    suspend fun restaurarEtiquetas(ids: List<String>)
    /** Guarda en un archivo (que elige el usuario) las listas, favoritas, etiquetas, estadísticas y letras. */
    suspend fun exportarCopia(destinoUri: String): Boolean
    /** Fusiona una copia con lo que hay. Devuelve el texto para el usuario. */
    suspend fun importarCopia(origenUri: String): String
    suspend fun exportarM3u(listaId: Long, destinoUri: String): Boolean
    suspend fun importarM3u(origenUri: String, nombreLista: String): String
    /** Ids de las canciones marcadas como favoritas. */
    val favoritos: Flow<Set<String>>
    suspend fun alternarFavorito(cancionId: String)
    /** Cuántas canciones ha ocultado el usuario (copias repetidas). Siguen en el móvil, solo no salen en la app. */
    val cantidadOcultas: Flow<Int>
    suspend fun ocultar(ids: List<String>)
    /** Vuelve a mostrar todas las ocultas. Devuelve cuántas. */
    suspend fun restaurarOcultas(): Int
    /** Borra del almacenamiento los ficheros de esas canciones (irreversible). Devuelve cuántos se borraron. */
    suspend fun eliminarArchivos(ids: List<String>): Int
}

/** Historial de escucha, solo local. */
interface EstadisticasRepositorio {
    val resumen: Flow<ResumenEscucha>
    /** Suma `ms` escuchados a una canción; `nueva` cuenta una reproducción más. */
    fun registrar(cancionId: String, ms: Long, nueva: Boolean)
    /** Lo escuchado de cada canción, con el reparto por horas del día. */
    val escuchas: Flow<Map<String, Escucha>>
    /** Resumen de un periodo (últimos 7 días, 30 días, 1 año). El historial por días empieza a contar desde que existe. */
    fun resumenDe(periodo: Periodo): Flow<ResumenEscucha>
    /** Todo el historial por días y horas, para el recap y las estadísticas ampliadas. */
    val historial: Flow<List<FilaHistorial>>
    /** Las canciones que pueden salir en el historial: la biblioteca y, además, las de YouTube Music que han sonado. */
    val escuchables: Flow<List<Cancion>>
    suspend fun borrar()
}

/** Análisis del sonido de cada canción (final real, y más adelante tempo y tonalidad). Se calcula una vez y se guarda. */
interface AnalisisRepositorio {
    /** Lo ya analizado, sin decodificar nada; null si aún no se ha hecho. */
    suspend fun guardado(cancionId: String): AnalisisCancion?
    /**
     * Lo guardado o, si no hay, analiza el archivo (puede tardar unos segundos) y lo guarda. Con `actualizar`, también
     * vuelve a analizar lo que se hizo con cálculos más antiguos (el análisis en segundo plano).
     */
    suspend fun analizar(cancion: Cancion, actualizar: Boolean = false): AnalisisCancion
    /** Si no está analizada o se analizó con cálculos más antiguos. */
    suspend fun necesitaAnalisis(cancionId: String): Boolean
    /** Cuántas canciones de la biblioteca están ya analizadas con los cálculos actuales. */
    suspend fun cuantasAnalizadas(): Int
    /** Todo lo ya analizado, por id de canción (para «Descubrir», que compara tempo y tonalidad). */
    suspend fun todosGuardados(): Map<String, AnalisisCancion>
    /**
     * Dónde empieza el estribillo en ms, cuadrado con el compás si se conoce: lo guardado o, si no hay, se busca ahora
     * y se guarda. Primero en la letra sincronizada (al momento) y, si no, en el sonido (la parte más intensa; hay que
     * decodificar parte de la canción, un par de segundos). null si no hay letra y el formato no se puede decodificar
     * fuera del reproductor. Con `actualizar`, también rehace lo buscado de una forma más antigua.
     */
    suspend fun estribillo(cancion: Cancion, actualizar: Boolean = false): Long?
    /**
     * Si aún no se ha buscado su estribillo, o se buscó de una forma más antigua (el análisis en segundo plano lo deja
     * hecho para «Descubrir»).
     */
    suspend fun necesitaEstribillo(cancionId: String): Boolean
}

/** Canciones descartadas en «Descubrir» para cada lista: ya no se vuelven a sugerir para esa lista. */
interface DescartesRepositorio {
    suspend fun descartadas(listaId: Long): Set<String>
    suspend fun descartar(listaId: Long, cancionId: String)
    /** Vuelve a poder sugerirse (deshacer un descarte). */
    suspend fun recuperar(listaId: Long, cancionId: String)
    /** Olvida todos los descartes de la lista. Devuelve cuántos había. */
    suspend fun olvidarDescartes(listaId: Long): Int
}

/** Transiciones elegidas por el usuario entre dos canciones concretas (sin ninguna, se usa el fundido de Ajustes). */
interface TransicionesRepositorio {
    suspend fun entre(deId: String, aId: String): Transicion?
    /** Guarda la transición de `deId` a `aId`; null la quita y vuelve a la automática. */
    suspend fun guardar(deId: String, aId: String, transicion: Transicion?)
    /** Todas las guardadas, por pareja (de, a): la tele las pide para mezclar igual que el móvil. */
    suspend fun todas(): Map<Pair<String, String>, Transicion>
}

/** Qué archivo tuyo suena en lugar de cada canción de YouTube Music, corregido a mano (ver [VersionesLocales]). */
interface VersionesRepositorio {
    /** Por el id de la de YouTube Music: el de tu archivo, o null si se quiere siempre la de YouTube. */
    val elegidas: Flow<Map<String, String?>>
    suspend fun elegir(enLineaId: String, cancionId: String?)
    /** Vuelve a lo automático. */
    suspend fun olvidarEleccion(enLineaId: String)
    /** Ignis Tube TV: deja justo estas, las del móvil. */
    suspend fun sustituirElegidas(todas: Map<String, String?>)
}

/**
 * Mezcla guardada de cada lista (propia o automática): el orden en que suena al reproducirla mezclada. Va aparte del
 * orden de la lista, que no se toca. Las transiciones de cada pareja se guardan en [TransicionesRepositorio].
 * `clave` sale de [ClaveMezcla].
 */
interface MezclasRepositorio {
    /** Ids de las canciones en el orden de la mezcla; vacía si aún no tiene. */
    suspend fun mezclaDe(clave: String): List<String>
    suspend fun guardarMezcla(clave: String, ids: List<String>)
    suspend fun borrarMezcla(clave: String)
}

/** Clave de la mezcla de una lista propia («lista:3») o de un mix automático («mix:auto:favoritas»). */
object ClaveMezcla {
    private const val LISTA = "lista:"
    private const val MIX = "mix:"
    fun lista(id: Long) = "$LISTA$id"
    fun mix(clave: String) = "$MIX$clave"
    /** Id de la lista propia, o null si la clave es de un mix. */
    fun listaId(clave: String): Long? = if (clave.startsWith(LISTA)) clave.removePrefix(LISTA).toLongOrNull() else null
    /** Clave del mix automático, o null si es de una lista propia. */
    fun mixClave(clave: String): String? = if (clave.startsWith(MIX)) clave.removePrefix(MIX) else null
}

/** Búsqueda de letras en un servicio en línea. Solo se usa cuando el usuario lo pide. */
interface LetrasEnLinea {
    /** Texto de la letra (LRC si está sincronizada), o null si no se encuentra. Lanza excepción si no hay red. */
    suspend fun buscar(cancion: Cancion): String?
}

interface ListasRepositorio {
    val listas: Flow<List<ListaReproduccion>>
    fun cancionesDe(listaId: Long): Flow<List<Cancion>>
    /** Ids de listas que contienen la canción. */
    fun listasDe(cancionId: String): Flow<Set<Long>>
    suspend fun crear(nombre: String): Long
    suspend fun renombrar(listaId: Long, nombre: String)
    suspend fun editar(listaId: Long, nombre: String, descripcion: String)
    /** Pone como portada de la lista la imagen elegida (se copia a la app); null la quita. */
    suspend fun fijarPortada(listaId: Long, imagenUri: String?)
    /** Usa como portada la de esta canción de la lista; null vuelve a la automática (la primera canción). */
    suspend fun fijarPortadaCancion(listaId: Long, cancionId: String?)
    suspend fun eliminar(listaId: Long)
    suspend fun anadir(listaId: Long, cancionId: String)
    suspend fun quitar(listaId: Long, cancionId: String)
    suspend fun mover(listaId: Long, desde: Int, hasta: Int)
}

/** Las listas que se rellenan solas ([ListaPorReglas]): aquí solo se guardan sus condiciones. */
interface ReglasRepositorio {
    val porReglas: Flow<List<ListaPorReglas>>
    /** La crea o, si ya hay una con ese id, la cambia. */
    suspend fun guardarReglas(l: ListaPorReglas)
    suspend fun borrarReglas(id: String)
}

interface ReproductorControl {
    val estado: StateFlow<EstadoReproductor>
    /** Ecualizador y demás ajustes de sonido. */
    val audio: StateFlow<AjustesAudio>
    fun reproducir(canciones: List<Cancion>, indice: Int)
    fun anadirALaCola(cancion: Cancion, tras: Boolean)
    fun quitarDeCola(indice: Int)
    fun insertarEnCola(posicion: Int, cancion: Cancion)
    fun moverEnCola(desde: Int, hasta: Int)
    /** Quita de la cola todo salvo la canción actual. */
    fun limpiarCola()
    /** La de YouTube Music en cuyo lugar suena tu archivo `cancionId` en esta cola; null si se pidió el archivo. */
    fun enLineaDe(cancionId: String): Cancion?
    /** Ha cambiado qué versión se quiere de la de YouTube Music `enLineaId`: se cambia en la cola, y si es la que suena, sigue por donde iba. */
    fun cambiarVersion(enLineaId: String)
    /** La cola que había antes de poner otra o de limpiarla; null si no hay ninguna que recuperar. */
    val colaAnterior: StateFlow<ColaAnterior?>
    /** Vuelve a la cola anterior, por donde iba (si suena la misma canción, sin cortarla). La de ahora pasa a ser la anterior. */
    fun recuperarCola()
    /** Olvida la cola anterior: al cambiar entre las colas guardadas ya no es de la que suena. */
    fun olvidarColaAnterior()
    /** Descarta el aviso de error y pasa a la siguiente canción. */
    fun saltarError()
    fun saltarA(indice: Int)
    /** Fuerza la salida de audio a un dispositivo (por id); null vuelve al automático. */
    fun fijarSalida(id: Int?)
    fun alternar()
    fun siguiente()
    fun anterior()
    fun buscar(ms: Long)
    fun aleatorio(activo: Boolean)
    fun repetir(modo: Repetir)
    fun temporizador(minutos: Int)
    /** Para la música al acabar `canciones` canciones, contando la que suena (1 = al acabar esta). 0 lo quita. */
    fun temporizadorCanciones(canciones: Int)
    fun actualizarAudio(cambio: (AjustesAudio) -> AjustesAudio)
    fun fijarVelocidad(velocidad: Float)
    /** Marca el inicio (A), luego el fin (B) del bucle, y después lo quita. */
    fun marcarBucle()
    fun quitarBucle()
    /** Actualiza la posición desde el motor (la interfaz la pide mientras suena). */
    fun refrescarPosicion()
    /** Las transiciones guardadas cambiaron: el motor las vuelve a leer. */
    fun recargarTransiciones()
    /**
     * La cola que suena es una mezcla («Reproducir mezclada» o «Mezclar»): donde no hay transición elegida se usa la
     * automática de [TransicionAutomatica] en vez del fundido de Ajustes. Reproducir otra cosa lo desactiva.
     */
    fun fijarMezclaAutomatica(activa: Boolean)
    /** Preescucha de una transición (editor de mezcla) o trozo de «Descubrir»: por dónde va, de 0 a 1; null si no suena nada. */
    val preescucha: StateFlow<Float?>
    /**
     * Suena solo el paso de `de` a `a` con la transición `t`: unos segundos antes, la mezcla y unos segundos después.
     * Lo que sonaba se pausa y sigue al acabar; la cola no se toca.
     */
    fun preescuchar(de: Cancion, a: Cancion, t: Transicion)
    fun detenerPreescucha()
    /**
     * Suena un trozo de `cancion` desde `desdeMs` («Descubrir»), con [preescucha] como progreso. Como la preescucha,
     * pausa lo que sonaba, que sigue con [detenerPreescucha]. Otra llamada cambia de trozo sin reanudar lo de antes.
     */
    fun escucharFragmento(cancion: Cancion, desdeMs: Long, duracionMs: Long = FRAGMENTO_MS)
    /** Pausa o sigue el trozo que suena (tocar la tarjeta). */
    fun pausarFragmento(pausa: Boolean)

    companion object {
        /** Lo que dura el trozo de cada tarjeta de «Descubrir». */
        const val FRAGMENTO_MS = 30_000L
    }
}
