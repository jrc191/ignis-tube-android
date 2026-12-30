package dev.arranque.musica.red

/**
 * Lo que hace el aparato que lleva la sesión (el móvil o, si no está, la tele), sin saber de HTTP ni de reproductores: junta las
 * reglas ([Sesion]), las órdenes pendientes de cada aparato y las esperas de quienes preguntan. `hacer` cumple las órdenes para este
 * aparato; `alCambiar` recibe la sesión cada vez que hay algo que enseñar en él.
 */
class CentroSesion(
    val yo: String,
    private val nombre: String,
    private val aparato: String,
    private val hacer: (OrdenRed) -> Unit,
    transferible: (CancionMando, String) -> Boolean,
    private val alCambiar: (SesionRed) -> Unit,
) {
    // Los números empiezan en la hora: si el servicio se reinicia, siguen creciendo.
    private val primera = System.currentTimeMillis()
    private val sesion = Sesion(primera, ::ordenar, transferible)
    private val colas = HashMap<String, ColaOrdenes>()
    /** La última cola que contó cada aparato y su firma: solo la mandan cuando cambia. */
    private val colaDe = HashMap<String, Pair<Int, List<CancionMando>>>()
    private val cerrojo = java.util.concurrent.locks.ReentrantLock()
    private val novedad = cerrojo.newCondition()
    /** Cuántas veces se ha avisado. Solo cambia con el cerrojo. */
    @Volatile private var novedades = 0L
    @Volatile private var cerrado = false

    /** La tele que se ofrece para cuando falte este aparato. */
    @Volatile var relevo: RelevoRed? = null
        set(v) { if (field != v) { field = v; sesion.tocar(); avisar() } }

    /** La revisión de las listas de este aparato. */
    @Volatile var listas: String? = null
        set(v) { if (field != v) { field = v; sesion.tocar(); avisar() } }

    fun foto(): SesionRed = sesion.foto(ahora()).copy(relevo = relevo, listas = listas)

    /** Lo que suena en este aparato. */
    fun contarme(e: EstadoAparatoRed, eraActivo: Boolean = false) = contar(yo, nombre, aparato, e, eraActivo)

    /** Lo que cuenta otro. */
    fun recibir(e: EstadoTeleRed) {
        val cola = synchronized(colaDe) {
            e.cola?.let { colaDe[e.tele] = e.firmaCola to it }
            colaDe[e.tele]?.takeIf { it.first == e.firmaCola }?.second.orEmpty()
        }
        // Si aún no ha llegado su cola, al menos la que suena.
        val conCola = e.cancion != null && cola.getOrNull(e.indiceCola)?.id == e.cancion.id
        contar(
            e.tele, e.nombre, e.aparato,
            EstadoAparatoRed(
                e.reproduciendo, e.posicionMs, e.duracionMs, if (conCola) cola else listOfNotNull(e.cancion), if (conCola) e.indiceCola else if (e.cancion != null) 0 else -1,
                if (conCola) e.desdeCola else e.desdeCola + e.indiceCola.coerceAtLeast(0), e.aleatorio, e.repetir, e.volumen,
            ),
            e.activo,
        )
    }

    private fun contar(id: String, nombre: String, aparato: String, e: EstadoAparatoRed, eraActivo: Boolean) {
        if (cerrado) return
        // Aquí se enseña siempre lo último; a los demás solo se les despierta si hay algo nuevo.
        if (sesion.contar(id, nombre, aparato, e, ahora(), eraActivo)) avisar() else alCambiar(foto())
    }

    /** Cada pocos segundos: quita a los que ya no avisan y suelta la sesión si lleva mucho en pausa. */
    fun revisar() { if (sesion.revisar(ahora(), yo)) avisar() }

    fun ordenar(para: String, o: OrdenRed) {
        if (para == yo) { hacer(o); return }
        cola(para).poner(o)
        despertar()
    }

    fun pasar(a: String): Boolean = sesion.pasar(a, ahora()).also { if (it) avisar() }

    /** Las órdenes para `aparato` posteriores a `desde`, esperando a que haya alguna. Null si ya no se lleva la sesión. */
    fun ordenesPara(aparato: String, desde: Long, esperaMs: Long): MandoRed? =
        esperar(esperaMs, { cola(aparato).respuesta(desde) }) { desde < 0 || it.ordenes.isNotEmpty() }

    /** La sesión en cuanto cambie respecto a `desde` (negativo: ya). Null si ya no se lleva. */
    fun esperarCambio(desde: Long, esperaMs: Long): SesionRed? = esperar(esperaMs, ::foto) { desde < 0 || it.seq != desde }

    /** Deja de llevar la sesión: los que esperan se enteran al momento. */
    fun cerrar() { cerrado = true; despertar() }

    /**
     * Se lee sin el cerrojo: leer la sesión pide el suyo, y quien la cambia lo tiene mientras avisa (se bloquearían uno a otro). Si
     * hay una novedad entre leer y esperar, se nota en [novedades] y se vuelve a leer.
     */
    private inline fun <T> esperar(esperaMs: Long, leer: () -> T, vale: (T) -> Boolean): T? {
        val hasta = System.nanoTime() + esperaMs.coerceIn(0, 30_000) * 1_000_000
        while (true) {
            val visto = novedades
            if (cerrado) return null
            val v = leer()
            if (vale(v) || hasta - System.nanoTime() <= 0) return v
            cerrojo.lock()
            try { if (novedades == visto) novedad.awaitNanos(hasta - System.nanoTime()) } finally { cerrojo.unlock() }
        }
    }

    private fun cola(de: String) = synchronized(colas) { colas.getOrPut(de) { ColaOrdenes(primera = primera) } }
    private fun avisar() { if (!cerrado) alCambiar(foto()); despertar() }
    private fun despertar() { cerrojo.lock(); try { novedades++; novedad.signalAll() } finally { cerrojo.unlock() } }
    private fun ahora() = System.currentTimeMillis()
}
