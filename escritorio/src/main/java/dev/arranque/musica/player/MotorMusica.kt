package dev.arranque.musica.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import dev.arranque.musica.data.AudioJson
import dev.arranque.musica.domain.AnalisisRepositorio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadisticasRepositorio
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.PoliticaRed
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.TipoSalida
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.escritorio.motor.EntornoMotor
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.Fuentes
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.PulsacionAuriculares
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** De dónde saca el motor lo que no es un archivo del aparato. Lo mismo que en el móvil; aquí lo usan [Fuentes] y [MotorMusica]. */
object FuentesEnLinea {
    @Volatile var resolutor: ResolutorAudio? = null
    @Volatile var politica: PoliticaRed? = null
    @Volatile var portada: ((videoId: String) -> String?)? = null
    @Volatile var cabeceras: ((uri: String) -> Map<String, String>)? = null
    @Volatile var radio: (suspend (semilla: Cancion) -> List<Cancion>)? = null
    @Volatile var respaldo: (suspend (Cancion) -> Cancion?)? = null
    @Volatile var inalcanzable: ((Cancion) -> Boolean)? = null
    @Volatile var copiaLocal: ((Cancion) -> Cancion?)? = null
    @Volatile var adelantar: (() -> Boolean)? = null
    val fallidas: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun preferirLocal(c: Cancion): Cancion {
        if (UriEnLinea.origen(c.uri) != Origen.YOUTUBE) return c
        val copia = copiaLocal?.invoke(c) ?: return c
        return if (copia.id in fallidas || inalcanzable?.invoke(copia) == true) c else copia
    }
}

/** El motor de sonido de la app en el PC, con lo que la interfaz del móvil espera de él: por dentro es [MotorEscritorio], sobre mpv. */
class MotorMusica private constructor(contexto: Context, val pc: MotorEscritorio) : ReproductorControl by pc {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val avisosRed: SharedFlow<String> get() = pc.avisos
    @Volatile var registro: EstadisticasRepositorio? = null
    var analisis: AnalisisRepositorio? by pc::analisis
    var transiciones: TransicionesRepositorio? by pc::transiciones
    var letras: (suspend (Cancion) -> Letra?)? by pc::letras

    /** Aquí la que entra ya espera cargada en su punto: no hay desajuste que contar. */
    val detalleMezcla: StateFlow<String?> = MutableStateFlow(null)

    private val colaMirada = CompletableDeferred<Unit>()
    /** Ya se ha puesto la cola de la última vez (o no había). */
    fun colaPuesta() { colaMirada.complete(Unit) }
    /** Hace algo cuando la cola guardada ya está puesta. */
    fun conLaCola(hacer: () -> Unit) { ambito.launch { colaMirada.await(); hacer() } }

    /** La biblioteca cambió: la cola toma los datos nuevos sin cortar lo que suena. */
    fun actualizarCanciones(nuevas: List<Cancion>) = pc.actualizarCanciones(nuevas.associateBy { it.id })

    init {
        AudioManager.puente = object : AudioManager.Puente {
            override var volumen: Int
                get() = pc.volumen.value
                set(v) { pc.fijarVolumen(v) }
            override val salidas get() = pc.salidas.value.filter { it.id != "auto" }.map { AudioDeviceInfo(it.id.hashCode(), tipo(it.nombre), it.nombre) }
            override fun alCambiarSalidas(f: () -> Unit): () -> Unit { val t = ambito.launch { pc.salidas.drop(1).collect { f() } }; return { t.cancel() } }
        }
        Fuentes.iniciar(contexto)
        pc.alBoton = { android.os.Handler().post(::contarPulsacion) }
    }

    private var pulsaciones = 0
    private val temporizador = javax.swing.Timer(450) { hacerPulsadas() }.apply { isRepeats = false }

    /** Ajustes → Sonido → «Varias pulsaciones»: una, dos o tres seguidas del botón de los auriculares. */
    private fun contarPulsacion() {
        if (!Ajustes.botonAuriculares) { alternar(); return }
        pulsaciones++
        val sinMas = (2..3).all { Ajustes.accionAuriculares(it) == PulsacionAuriculares.NADA }
        if (pulsaciones >= 3 || sinMas) { temporizador.stop(); hacerPulsadas() } else temporizador.restart()
    }

    private fun hacerPulsadas() {
        val n = pulsaciones.coerceIn(1, 3)
        pulsaciones = 0
        when (Ajustes.accionAuriculares(n)) {
            PulsacionAuriculares.ALTERNAR -> alternar()
            PulsacionAuriculares.SIGUIENTE -> siguiente()
            PulsacionAuriculares.ANTERIOR -> anterior()
            PulsacionAuriculares.ADELANTAR -> buscar(estado.value.posicionMs + 10_000)
            PulsacionAuriculares.ATRASAR -> buscar(estado.value.posicionMs - 10_000)
            PulsacionAuriculares.NADA -> Unit
        }
    }

    private fun tipo(nombre: String) = when (MotorEscritorio.tipoDe(nombre)) {
        TipoSalida.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        TipoSalida.USB -> AudioDeviceInfo.TYPE_USB_DEVICE
        TipoSalida.CABLE -> AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        else -> if ("hdmi" in nombre.lowercase() || "nvidia" in nombre.lowercase()) AudioDeviceInfo.TYPE_HDMI else AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    }

    companion object {
        /** `-Dignis.ao=null` al desarrollar en un equipo sin tarjeta de sonido. */
        @Volatile var opcionesMpv: Map<String, String> = System.getProperty("ignis.ao")?.let { mapOf("ao" to it) }.orEmpty()
        @Volatile private var instancia: MotorMusica? = null
        fun existente(): MotorMusica? = instancia

        fun obtener(contexto: Context): MotorMusica = instancia ?: synchronized(this) { instancia ?: crear(contexto.applicationContext).also { instancia = it } }

        private fun crear(contexto: Context): MotorMusica {
            val prefs = contexto.getSharedPreferences("reproductor", Context.MODE_PRIVATE)
            val entorno = object : EntornoMotor {
                override fun leer(clave: String) = prefs.getString(clave, null)?.takeIf { it.isNotEmpty() }
                override fun guardar(clave: String, valor: String) { prefs.edit().apply { if (valor.isEmpty()) remove(clave) else putString(clave, valor) }.apply() }
                override fun direccion(c: Cancion) = Fuentes.direccion(c)
                override suspend fun radio(semilla: Cancion) = FuentesEnLinea.radio?.invoke(semilla).orEmpty()
                override suspend fun respaldo(c: Cancion) = FuentesEnLinea.respaldo?.invoke(c)
                override fun inalcanzable(c: Cancion) = FuentesEnLinea.inalcanzable?.invoke(c) == true
                override fun preferirLocal(c: Cancion) = FuentesEnLinea.preferirLocal(c)
                override fun fallida(c: Cancion) { FuentesEnLinea.fallidas += c.id }
                override suspend fun adelantar(actual: Cancion, siguiente: Cancion) = Fuentes.adelantar(actual, siguiente)
                override fun ahorro() = FuentesEnLinea.politica?.ahorro == true
                override fun escuchado(c: Cancion, ms: Long, nueva: Boolean) { instancia?.registro?.registrar(c.id, ms, nueva) }
            }
            return MotorMusica(contexto, MotorEscritorio(entorno, AudioJson.leer(prefs.getString("audio", null)), AudioJson::escribir, opcionesMpv))
        }
    }
}
