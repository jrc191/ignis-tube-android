package dev.arranque.musica.red

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Una sola sesión para todos los aparatos: suena en uno y los demás lo ven y lo manejan. La lleva el móvil, que es con quien se
 * emparejan la tele y el PC; ellos la siguen por estas rutas, con su token. Si el móvil no está, la lleva la tele por las mismas
 * rutas ([RelevoRed]); mientras no le toca, responde 503. Es una ampliación del contrato v1: un móvil sin actualizar responde 404.
 */
object RutasSesion {
    /** `GET ?desde=<seq>&espera=<ms>`: la [SesionRed], en cuanto cambie respecto a `desde` o al acabar la espera. */
    const val SESION = "/v1/sesion"
    /** `POST ?para=<id>` con una [OrdenRed]: el móvil se la hace llegar a ese aparato. */
    const val ORDEN = "/v1/sesion/orden"
    /** `POST ?a=<id>`: lo que suena pasa a ese aparato, por donde iba. 409 si allí no se puede oír. */
    const val PASAR = "/v1/sesion/pasar"
}

/** Un aparato de la sesión. `aparato` es de los de [EstadoTeleRed] («movil», «tele», «pc»). */
@Serializable
data class AparatoRed(val id: String, val nombre: String, val aparato: String, val estado: EstadoAparatoRed)

/** Todos los aparatos conectados y en cuál se está escuchando (`activo`, también en pausa; null si en ninguno hace rato). */
@Serializable
data class SesionRed(val seq: Long, val activo: String? = null, val aparatos: List<AparatoRed> = emptyList(), val relevo: RelevoRed? = null,
    /** La revisión de las listas y favoritas de quien la lleva ([DiarioListas.rev]): si no es la de este aparato, toca sincronizarlas. */
    val listas: String? = null,
) {
    fun de(id: String?): AparatoRed? = aparatos.firstOrNull { it.id == id }
}

/**
 * La tele que lleva la sesión cuando falta el móvil y la llave para entrar en ella. La da la tele y el móvil la reparte entre los
 * aparatos emparejados con él: así no hay que emparejarlos entre sí.
 */
@Serializable
data class RelevoRed(val id: String, val nombre: String, val host: String, val puerto: Int, val clave: String) {
    companion object {
        /** Cómo se anuncia por mDNS, por si cambia de dirección mientras no está el móvil. */
        const val TIPO_SERVICIO = "_ignisrelevo._tcp"
        const val PUERTO_PREFERIDO = 47322
    }
}

/**
 * El empalme al cambiar quién lleva la sesión: los aparatos entran en la nueva de uno en uno, y hasta que llega el que suena no se
 * sabe que se escucha en él. Ese momento se sigue enseñando lo de antes.
 */
class Empalme(private val antes: SesionRed?, private val inicioMs: Long) {
    // Si se escuchaba en el móvil y es él quien se ha ido, no hay a quién esperar.
    private val espera = antes?.de(antes.activo)?.let { it.aparato != EstadoTeleRed.APARATO_MOVIL } == true
    fun abierto(ahoraMs: Long) = espera && ahoraMs - inicioMs < MARGEN_MS
    /** Si `s` ya se puede enseñar. */
    fun vale(s: SesionRed, ahoraMs: Long): Boolean = s.activo != null || !abierto(ahoraMs)

    private companion object { const val MARGEN_MS = 8_000L }
}

/**
 * Las reglas de la sesión, sin red ni reproductor: quién cuenta qué ([contar]), quién es el activo y a quién hay que callar.
 * `ordenar` hace llegar una orden a un aparato; `transferible` dice si una canción se puede oír en un aparato de ese tipo. `primera` es el
 * primer número de la sesión: si el servicio se reinicia, tiene que ser mayor que los de antes.
 */
class Sesion(primera: Long, private val ordenar: (String, OrdenRed) -> Unit, private val transferible: (CancionMando, String) -> Boolean) {
    private class Puesto(val nombre: String, val aparato: String, val estado: EstadoAparatoRed, val hora: Long) {
        fun ahora(t: Long): EstadoAparatoRed =
            if (!estado.reproduciendo) estado
            else estado.copy(posicionMs = (estado.posicionMs + t - hora).let { if (estado.duracionMs > 0) it.coerceAtMost(estado.duracionMs) else it })
    }

    private val puestos = LinkedHashMap<String, Puesto>()
    /** A quién se ha mandado callar y cuándo: sus avisos de «sonando» que ya venían de camino no cuentan. */
    private val callando = HashMap<String, Long>()
    /** A quién se le acaba de pasar la música, cuál y cuándo: hasta que la ponga, sus avisos aún hablan de lo de antes. */
    private var llegando: Triple<String, String, Long>? = null
    private var activo: String? = null
    private var sonoMs = 0L
    private var seq = primera

    /**
     * Lo que cuenta un aparato de sí mismo. Si acaba de ponerse a sonar, pasa a ser el activo y se pausa a los demás: así da igual
     * desde dónde se empiece. Con `eraActivo` (se escuchaba en él en la sesión de antes) lo sigue siendo aunque esté en pausa.
     * Devuelve si ha cambiado algo que se vea.
     */
    @Synchronized
    fun contar(id: String, nombre: String, aparato: String, contado: EstadoAparatoRed, ahoraMs: Long, eraActivo: Boolean = false): Boolean {
        val antes = puestos[id]
        llegando?.let { (a, cancion, cuando) ->
            if (a == id && antes != null) {
                if (contado.cancion?.id != cancion && ahoraMs - cuando < GRACIA_MS) return false
                llegando = null
            }
        }
        val callado = callando[id]
        val deCamino = contado.reproduciendo && callado != null && ahoraMs - callado < GRACIA_MS
        if (!deCamino) callando.remove(id)
        val estado = if (deCamino) contado.copy(reproduciendo = false) else contado
        puestos[id] = Puesto(nombre, aparato, estado, ahoraMs)
        var cambio = antes == null || antes.nombre != nombre || visible(antes.estado) != visible(estado) || abs(antes.ahora(ahoraMs).posicionMs - estado.posicionMs) > SALTO_MS
        if (estado.reproduciendo) {
            val otroSuena = puestos.any { (k, p) -> k != id && p.estado.reproduciendo }
            val empieza = antes != null && !antes.estado.reproduciendo
            // Uno que aparece ya sonando (se acaba de conectar) no corta a nadie.
            if (id != activo && (empieza || !otroSuena)) {
                activo = id
                cambio = true
                for ((k, p) in puestos) if (k != id && p.estado.reproduciendo) callar(k, ahoraMs)
            }
            if (id == activo) sonoMs = ahoraMs
        }
        if (eraActivo && activo == null && estado.cancion != null) { activo = id; sonoMs = ahoraMs; cambio = true }
        if (cambio) seq++
        return cambio
    }

    /** Ha cambiado algo más que se cuenta con la sesión. */
    @Synchronized
    fun tocar() { seq++ }

    private fun callar(id: String, ahoraMs: Long) {
        callando[id] = ahoraMs
        ordenar(id, OrdenRed(0, TipoOrden.PAUSAR.name))
    }

    /** Todo menos la posición, que avanza sola. */
    private fun visible(e: EstadoAparatoRed) = e.copy(posicionMs = 0)

    /** Quita los que ya no avisan (menos `siempre`, que es el propio móvil) y olvida al activo si lleva mucho en pausa. */
    @Synchronized
    fun revisar(ahoraMs: Long, siempre: String): Boolean {
        val fuera = puestos.filter { (k, p) -> k != siempre && !teleViva(p.hora, ahoraMs) }.keys.toList()
        fuera.forEach { puestos.remove(it) }
        val a = activo
        val olvidado = a != null && (a !in puestos || (!puestos.getValue(a).estado.reproduciendo && ahoraMs - sonoMs > OLVIDO_MS))
        if (olvidado) activo = null
        return (fuera.isNotEmpty() || olvidado).also { if (it) seq++ }
    }

    /**
     * Pasa lo que suena al aparato `a`: la misma cola (sin lo que solo está en el de origen), la misma canción y el mismo punto. Si
     * no suena nada en ninguno, `a` queda como activo con lo suyo. Devuelve si se ha podido.
     */
    @Synchronized
    fun pasar(a: String, ahoraMs: Long): Boolean {
        val destino = puestos[a] ?: return false
        if (a == activo) return true
        val origen = activo?.let { puestos[it] }
        val e = origen?.ahora(ahoraMs)
        val suena = e?.cancion
        if (e != null && suena != null) {
            if (!transferible(suena, destino.aparato)) return false
            val valen = e.cola.withIndex().filter { transferible(it.value, destino.aparato) }
            val indice = valen.indexOfFirst { it.index == e.indiceCola }
            val cola = valen.map { it.value }
            ordenar(a, OrdenRed(0, TipoOrden.REPRODUCIR.name, cola, indice, e.posicionMs))
            ordenar(a, OrdenRed(0, TipoOrden.ALEATORIO.name, valor = if (e.aleatorio) 1 else 0))
            ordenar(a, OrdenRed(0, TipoOrden.REPETIR.name, texto = e.repetir))
            if (!e.reproduciendo) ordenar(a, OrdenRed(0, TipoOrden.PAUSAR.name))
            else callar(activo!!, ahoraMs)
            llegando = Triple(a, suena.id, ahoraMs)
            callando.remove(a)
            // Se enseña ya como va a quedar, sin esperar a que el aparato lo cuente.
            puestos[a] = Puesto(destino.nombre, destino.aparato, e.copy(cola = cola, indiceCola = indice, desdeCola = 0, volumen = destino.estado.volumen), ahoraMs)
            puestos[activo!!] = Puesto(origen.nombre, origen.aparato, e.copy(reproduciendo = false), ahoraMs)
        }
        activo = a
        sonoMs = ahoraMs
        seq++
        return true
    }

    /** La sesión tal como está ahora. La cola solo va entera en el activo: es la única que se enseña. */
    @Synchronized
    fun foto(ahoraMs: Long): SesionRed = SesionRed(
        seq, activo,
        puestos.map { (id, p) ->
            val e = p.ahora(ahoraMs)
            AparatoRed(id, p.nombre, p.aparato, if (id == activo) e else e.copy(cola = listOfNotNull(e.cancion), indiceCola = if (e.cancion == null) -1 else 0, desdeCola = 0))
        },
    )

    companion object {
        /** Tras este rato en pausa, el activo deja de serlo: lo siguiente que se ponga suena donde se pone. */
        const val OLVIDO_MS = 10 * 60_000L
        private const val SALTO_MS = 1_500L
        /** Lo que puede tardar un aparato en hacer una orden y contarlo. */
        private const val GRACIA_MS = 6_000L
    }
}
