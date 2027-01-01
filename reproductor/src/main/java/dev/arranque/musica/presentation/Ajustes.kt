package dev.arranque.musica.presentation

import dev.arranque.musica.domain.SeccionInicio
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ModoTema { SISTEMA, CLARO, OSCURO }

/** Lo que puede hacer el botón de los auriculares con 1, 2 o 3 pulsaciones. */
enum class PulsacionAuriculares(val etiqueta: String) {
    ALTERNAR("Reproducir / pausa"), SIGUIENTE("Siguiente"), ANTERIOR("Anterior"),
    ADELANTAR("Adelantar 10 s"), ATRASAR("Atrasar 10 s"), NADA("Nada"),
}

/**
 * Estilo de toda la interfaz. MATERIAL es el de siempre; CRISTAL, el alternativo: fondo negro (o gris claro), títulos
 * grandes, barra de pestañas flotante de vidrio y ajustes en tarjetas agrupadas. PRISMA parte de Cristal: neutros, un solo
 * acento y cristal líquido solo en lo que flota (ver `Prisma.kt`).
 */
enum class EstiloApp(val etiqueta: String, val descripcion: String) {
    MATERIAL("Material", "El aspecto de siempre de Ignis, con Material 3"),
    CRISTAL("Cristal", "Títulos grandes, barra de pestañas flotante de vidrio y ajustes en tarjetas"),
    ESCENA("Escena", "Negro, verde y portadas a lo grande, como las apps de música de la tele"),
    PRISMA("Prisma", "Neutro, con un solo color y cristal líquido en lo que flota: manda la música"),
}

/**
 * Ajustes de la app. Cada propiedad es estado de Compose guardado en SharedPreferences, así que la interfaz
 * se redibuja sola al cambiarla. Se inicia una vez desde la actividad.
 */
object Ajustes {
    private lateinit var prefs: SharedPreferences

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.applicationContext.getSharedPreferences("musica_ajustes", Context.MODE_PRIVATE)
        // La primera vez que se abre no hay nada guardado. Quien actualiza ya tiene ajustes: no le sale la bienvenida.
        if (!prefs.contains("intro_pendiente")) prefs.edit().putBoolean("intro_pendiente", prefs.all.isEmpty()).apply()
        introPendiente = prefs.getBoolean("intro_pendiente", false)
        Marcadores.iniciar(contexto)
        Colas.iniciar(contexto)
        tema = ModoTema.entries.firstOrNull { it.name == prefs.getString("tema", "") } ?: ModoTema.SISTEMA
        amoled = prefs.getBoolean("amoled", false)
        colorDinamico = prefs.getBoolean("color_dinamico", false)
        tamanoUi = prefs.getFloat("tamano_ui", 1f)
        velocidadAnim = prefs.getFloat("velocidad_anim", 1f)
        fuenteSistema = prefs.getBoolean("fuente_sistema", false)
        desenfoque = prefs.getBoolean("desenfoque", true)
        // Antes había un solo interruptor para los dos bordes: si se apagó, los dos empiezan apagados.
        val ambos = prefs.getBoolean("desenfoque_bordes", true)
        desenfoqueArriba = prefs.getBoolean("desenfoque_borde_arriba", ambos)
        desenfoqueAbajo = prefs.getBoolean("desenfoque_borde_abajo", ambos)
        // Antes solo se podían quitar dos partes de Inicio, cada una con su ajuste.
        inicioOcultas = prefs.getStringSet("inicio_ocultas", null)?.mapNotNullTo(HashSet()) { n -> SeccionInicio.entries.firstOrNull { it.name == n } }
            ?: buildSet {
                if (!prefs.getBoolean("seguir_escuchando", true)) add(SeccionInicio.SEGUIR)
                if (!prefs.getBoolean("mixes_inicio", true)) add(SeccionInicio.MIXES)
            }
        escaneoAutomatico = prefs.getBoolean("escaneo_auto", true)
        mismasCanciones = prefs.getBoolean("mismas_canciones", false)
        copiarAlMovil = prefs.getBoolean("copiar_al_movil", true)
        aceptarCopias = prefs.getBoolean("aceptar_copias", true)
        conectarSolo = prefs.getBoolean("conectar_solo", true)
        analisisAlCargar = prefs.getBoolean("analisis_al_cargar", true)
        letraTamano = prefs.getFloat("letra_tamano", 1f)
        letraDesfaseMs = prefs.getLong("letra_desfase", 0L)
        pantallaEncendidaLetra = prefs.getBoolean("letra_pantalla", true)
        fotosArtistas = prefs.getBoolean("fotos_artistas", true)
        colorSegunCancion = prefs.getBoolean("color_cancion", false)
        eqPro = prefs.getBoolean("eq_pro", false)
        letraAutomatica = prefs.getBoolean("letra_auto", true)
        aleatorioInteligente = prefs.getBoolean("aleatorio_inteligente", true)
        mostrarVelocidad = prefs.getBoolean("mostrar_velocidad", true)
        mostrarBucle = prefs.getBoolean("mostrar_bucle", true)
        animaciones = prefs.getBoolean("animaciones", true)
        vibracion = prefs.getBoolean("vibracion", true)
        animacionesApagadas = prefs.getStringSet("animaciones_apagadas", emptySet()).orEmpty()
            .mapNotNull { n -> Animacion.entries.firstOrNull { it.name == n } }.toSet()
        pararAlQuitar = prefs.getBoolean("parar_al_quitar", false)
        estilo = EstiloApp.entries.firstOrNull { it.name == prefs.getString("estilo", "") } ?: EstiloApp.ESCENA
        // Ignis Tube: el estilo Escena llega como el de serie. Se pone una sola vez también a quien ya tenía otro; si luego
        // se cambia en Apariencia, se respeta.
        if (!prefs.getBoolean("estilo_escena_puesto", false)) {
            estilo = EstiloApp.ESCENA
            prefs.edit().putString("estilo", EstiloApp.ESCENA.name).putBoolean("estilo_escena_puesto", true).apply()
        }
        acento = prefs.getInt("acento", -1)
        transparenciaVidrio = prefs.getFloat("transparencia_vidrio", 0.6f)
        letraPorPalabras = prefs.getBoolean("letra_palabras", true)
        letraFuera = prefs.getBoolean("letra_fuera", true)
        versoEnVivo = prefs.getBoolean("verso_en_vivo", false)
        versosVisibles = prefs.getBoolean("versos_visibles", true)
        letraSobreVideoEscena = prefs.getBoolean("letra_sobre_video", false)
        letraSinFondo = prefs.getBoolean("letra_sin_fondo", dev.arranque.musica.tele.Tele.enPc)
        letraSobreVideoOtros = prefs.getBoolean("letra_sobre_video_otros", true)
        videoDeFondoEscena = prefs.getBoolean("video_de_fondo_escena", true)
        videoDeFondoOtros = prefs.getBoolean("video_de_fondo", false)
        pieTarjeta = dev.arranque.musica.compartir.PieTarjeta(
            dev.arranque.musica.compartir.MarcaTarjeta.entries.firstOrNull { it.name == prefs.getString("tarjeta_marca", null) } ?: dev.arranque.musica.compartir.MarcaTarjeta.COMPLETA,
            prefs.getBoolean("tarjeta_rotulo", true), prefs.getBoolean("tarjeta_letra", true),
        )
        videoEntero = prefs.getBoolean("video_entero", false)
        controlesTransparentes = prefs.getBoolean("controles_transparentes", false)
        letraAlineacion = AlineacionLetra.entries.firstOrNull { it.name == prefs.getString("letra_alineacion", null) } ?: AlineacionLetra.ESTILO
        pistasMover = prefs.getInt("pistas_mover", 0)
        sitios.clear()
        for (k in SITIOS) prefs.getString("sitio_$k", null)?.split(' ')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 }
            ?.let { sitios[k] = androidx.compose.ui.geometry.Offset(it[0], it[1]) }
        letraNetease = prefs.getBoolean("letra_netease", true)
        botonAuriculares = prefs.getBoolean("boton_auriculares", true)
        seguirCerrada = prefs.getBoolean("seguir_cerrada", true)
        avisarVersiones = prefs.getBoolean("avisar_versiones", contexto.packageName.startsWith("dev.arranque.tube.pc"))   // en el PC no hay tienda que las traiga
        versionOmitida = prefs.getString("version_omitida", null)
        ultimaComprobacionVersiones = prefs.getLong("ultima_comprobacion_versiones", 0L)
        accionesAuriculares = (1..3).map { n ->
            PulsacionAuriculares.entries.firstOrNull { it.name == prefs.getString("auriculares_$n", "") } ?: porDefectoAuriculares[n - 1]
        }
        vistaCanciones = VistaCanciones.entries.firstOrNull { it.name == prefs.getString("vista_canciones", "") } ?: VistaCanciones.LISTA
    }

    /** Móvil: aún no se ha visto la intro con la bienvenida. */
    var introPendiente = false; private set
    fun introVista() { introPendiente = false; prefs.edit().putBoolean("intro_pendiente", false).apply() }

    var tema by mutableStateOf(ModoTema.SISTEMA); private set
    var amoled by mutableStateOf(false); private set
    var colorDinamico by mutableStateOf(false); private set
    var tamanoUi by mutableStateOf(1f); private set
    var velocidadAnim by mutableStateOf(1f); private set
    var fuenteSistema by mutableStateOf(false); private set
    var desenfoque by mutableStateOf(true); private set
    /** Las partes de Inicio que se han quitado (en el móvil y en la tele, y en todos los estilos). */
    var inicioOcultas by mutableStateOf(emptySet<SeccionInicio>()); private set
    var escaneoAutomatico by mutableStateOf(true); private set
    /** Compartir con la tele y el PC al abrir la app, si hay alguno emparejado. */
    var conectarSolo by mutableStateOf(true); private set
    /** En el PC: copiar en él la música del móvil y, con `copiarAlMovil`, también la suya en el móvil. */
    var mismasCanciones by mutableStateOf(false); private set
    var copiarAlMovil by mutableStateOf(true); private set
    /** En el móvil: guardar la música que le mande el PC. */
    var aceptarCopias by mutableStateOf(true); private set
    /** Analiza la biblioteca (tempo, tonalidad, final del sonido) mientras el móvil carga. */
    var analisisAlCargar by mutableStateOf(true); private set
    var letraTamano by mutableStateOf(1f); private set
    var letraDesfaseMs by mutableStateOf(0L); private set
    var pantallaEncendidaLetra by mutableStateOf(true); private set
    var fotosArtistas by mutableStateOf(true); private set
    var colorSegunCancion by mutableStateOf(false); private set
    /** Ecualizador: false = sencillo (graves, medios, agudos y presets), true = pro (paramétrico). */
    var eqPro by mutableStateOf(false); private set
    /** Busca sola la letra de cada canción la primera vez que suena. */
    var letraAutomatica by mutableStateOf(true); private set
    /** El aleatorio de la app evita dos canciones seguidas del mismo artista. */
    var aleatorioInteligente by mutableStateOf(true); private set
    /** Muestran u ocultan «Velocidad» y «Bucle A-B» en el menú del reproductor. */
    var mostrarVelocidad by mutableStateOf(true); private set
    var mostrarBucle by mutableStateOf(true); private set
    var vistaCanciones by mutableStateOf(VistaCanciones.LISTA); private set
    /** Interruptor general: apagado, todas las animaciones de la app son instantáneas. */
    var animaciones by mutableStateOf(true); private set
    /** Vibración suave en los gestos (umbrales, reordenar, índice) y en el Recap. */
    var vibracion by mutableStateOf(true); private set
    /** Animaciones opcionales que el usuario ha apagado una a una. */
    var animacionesApagadas by mutableStateOf<Set<Animacion>>(emptySet()); private set

    /** Al quitar la app de recientes, la música se para y el servicio se cierra (si no, sigue sonando). */
    var pararAlQuitar by mutableStateOf(false); private set
    fun fijarPararAlQuitar(v: Boolean) { pararAlQuitar = v; prefs.edit().putBoolean("parar_al_quitar", v).apply() }

    var estilo by mutableStateOf(EstiloApp.ESCENA); private set
    fun fijarEstilo(v: EstiloApp) { estilo = v; prefs.edit().putString("estilo", v.name).apply() }
    /** Color de acento elegido (índice en [Acentos.lista]); -1 = el del estilo (verde en Material, azul en Cristal). */
    var acento by mutableStateOf(-1); private set
    fun fijarAcento(v: Int) { acento = v; prefs.edit().putInt("acento", v).apply() }
    /** Vidrio del estilo Cristal: 0 = muy tintado (opaco), 1 = muy claro (se ve más lo de detrás). */
    var transparenciaVidrio by mutableStateOf(0.6f); private set
    fun fijarTransparenciaVidrio(v: Float) { transparenciaVidrio = v.coerceIn(0f, 1f); prefs.edit().putFloat("transparencia_vidrio", transparenciaVidrio).apply() }

    /** Resalta la letra palabra a palabra cuando el LRC trae tiempos por palabra. */
    var letraPorPalabras by mutableStateOf(true); private set
    fun fijarLetraPorPalabras(v: Boolean) { letraPorPalabras = v; prefs.edit().putBoolean("letra_palabras", v).apply() }
    /** Muestra el verso que suena en la notificación y en el widget grande. */
    var letraFuera by mutableStateOf(true); private set
    /** Experimental: el verso que suena sobre el vídeo o la portada del reproductor ([VersoEnVivo]). */
    var versoEnVivo by mutableStateOf(false); private set
    fun fijarVersoEnVivo(v: Boolean) { versoEnVivo = v; prefs.edit().putBoolean("verso_en_vivo", v).apply(); if (v) fijarVersosVisibles(true) }
    /** Con lo anterior activado, si ahora se enseñan (se cambia desde el propio reproductor). */
    var versosVisibles by mutableStateOf(true); private set
    /**
     * La letra se abre sobre el vídeo o la portada, con los botones a la vista, y no en una hoja aparte. Se puede en los tres
     * estilos, pero cada uno empieza a su manera: Escena, en la hoja; Material y Cristal, encima.
     */
    val letraSobreVideo: Boolean get() = if (esEscena) letraSobreVideoEscena else letraSobreVideoOtros
    private var letraSobreVideoEscena by mutableStateOf(false)
    private var letraSobreVideoOtros by mutableStateOf(true)
    fun fijarLetraSobreVideo(v: Boolean) {
        if (esEscena) letraSobreVideoEscena = v else letraSobreVideoOtros = v
        prefs.edit().putBoolean(if (esEscena) "letra_sobre_video" else "letra_sobre_video_otros", v).apply()
    }
    /** Los controles del reproductor y los versos, sin panel, velo ni fondo. */
    var controlesTransparentes by mutableStateOf(false); private set
    fun fijarControlesTransparentes(v: Boolean) { controlesTransparentes = v; prefs.edit().putBoolean("controles_transparentes", v).apply() }
    /** La letra (los versos y la entera) directamente sobre el vídeo o la portada, sin caja y sin oscurecerlos. En el PC, de fábrica. */
    var letraSinFondo by mutableStateOf(false); private set
    fun fijarLetraSinFondo(v: Boolean) { letraSinFondo = v; prefs.edit().putBoolean("letra_sin_fondo", v).apply() }
    var letraAlineacion by mutableStateOf(AlineacionLetra.ESTILO); private set
    fun fijarLetraAlineacion(v: AlineacionLetra) { letraAlineacion = v; prefs.edit().putString("letra_alineacion", v.name).apply() }
    /** Dónde se ha dejado la letra al arrastrarla ([claveSitio]); sin entrada, en su sitio de siempre. */
    val sitios = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Offset>()
    private val SITIOS = listOf("verso_v", "verso_h", "letra_v", "letra_h")
    fun fijarSitio(clave: String, s: androidx.compose.ui.geometry.Offset) {
        sitios[clave] = s
        pistasMover = PISTAS_MOVER
        prefs.edit().putString("sitio_$clave", "${s.x} ${s.y}").putInt("pistas_mover", pistasMover).apply()
    }
    fun olvidarSitios() { sitios.clear(); prefs.edit().apply { SITIOS.forEach { remove("sitio_$it") } }.apply() }
    private const val PISTAS_MOVER = 3
    private var pistasMover by mutableStateOf(0)
    val tocaPistaMover get() = pistasMover < PISTAS_MOVER
    fun pistaMoverVista() { pistasMover++; prefs.edit().putInt("pistas_mover", pistasMover).apply() }
    /** En horizontal, el vídeo llena la pantalla en vez de ir a un lado. Escena empieza con él de fondo; Material y Cristal, a un lado. */
    val videoDeFondo: Boolean get() = if (esEscena) videoDeFondoEscena else videoDeFondoOtros
    private var videoDeFondoEscena by mutableStateOf(true)
    private var videoDeFondoOtros by mutableStateOf(false)
    /** En horizontal con el vídeo de fondo: entero, con la portada desenfocada a los lados, o recortado para llenar la pantalla. */
    var videoEntero by mutableStateOf(false); private set
    fun fijarVideoEntero(v: Boolean) { videoEntero = v; prefs.edit().putBoolean("video_entero", v).apply() }
    /** Qué lleva abajo la tarjeta de compartir: el logo, el nombre de la app, el texto «Vídeo musical» y la letra. */
    var pieTarjeta by mutableStateOf(dev.arranque.musica.compartir.PieTarjeta()); private set
    fun fijarPieTarjeta(v: dev.arranque.musica.compartir.PieTarjeta) {
        pieTarjeta = v
        prefs.edit().putString("tarjeta_marca", v.marca.name).putBoolean("tarjeta_rotulo", v.rotulo).putBoolean("tarjeta_letra", v.letra).apply()
    }
    fun fijarVideoDeFondo(v: Boolean) {
        if (esEscena) videoDeFondoEscena = v else videoDeFondoOtros = v
        prefs.edit().putBoolean(if (esEscena) "video_de_fondo_escena" else "video_de_fondo", v).apply()
    }
    fun fijarVersosVisibles(v: Boolean) { versosVisibles = v; prefs.edit().putBoolean("versos_visibles", v).apply() }
    fun fijarLetraFuera(v: Boolean) { letraFuera = v; prefs.edit().putBoolean("letra_fuera", v).apply() }
    /** Si LRCLIB no tiene la letra sincronizada, se prueba también en NetEase Cloud Music (solo título, artista y duración). */
    var letraNetease by mutableStateOf(true); private set

    /** «Reproducir» desde los auriculares o el coche sigue la música aunque la app esté cerrada. */
    var seguirCerrada by mutableStateOf(true); private set
    fun fijarSeguirCerrada(v: Boolean) { seguirCerrada = v; prefs.edit().putBoolean("seguir_cerrada", v).apply() }
    /** El botón de los auriculares cuenta pulsaciones (1, 2 o 3) y hace lo elegido para cada una. */
    var botonAuriculares by mutableStateOf(true); private set
    fun fijarBotonAuriculares(v: Boolean) { botonAuriculares = v; prefs.edit().putBoolean("boton_auriculares", v).apply() }

    /** Avisar de nuevas versiones (consulta las publicadas en GitHub una vez al día). Apagado de serie: sin conexiones que no se pidan. */
    var avisarVersiones by mutableStateOf(false); private set
    fun fijarAvisarVersiones(v: Boolean) { avisarVersiones = v; prefs.edit().putBoolean("avisar_versiones", v).apply() }
    /** La última versión de la que ya se mandó notificación. */
    val versionAvisada: String? get() = prefs.getString("version_avisada", null)
    fun fijarVersionAvisada(v: String) { prefs.edit().putString("version_avisada", v).apply() }
    var versionOmitida by mutableStateOf<String?>(null); private set
    fun fijarVersionOmitida(v: String?) { versionOmitida = v; prefs.edit().putString("version_omitida", v).apply() }
    var ultimaComprobacionVersiones by mutableStateOf(0L); private set
    fun fijarUltimaComprobacionVersiones(v: Long) { ultimaComprobacionVersiones = v; prefs.edit().putLong("ultima_comprobacion_versiones", v).apply() }
    private val porDefectoAuriculares = listOf(PulsacionAuriculares.ALTERNAR, PulsacionAuriculares.SIGUIENTE, PulsacionAuriculares.ANTERIOR)
    var accionesAuriculares by mutableStateOf(porDefectoAuriculares); private set
    fun accionAuriculares(pulsaciones: Int): PulsacionAuriculares = accionesAuriculares.getOrElse(pulsaciones - 1) { PulsacionAuriculares.NADA }
    fun fijarAccionAuriculares(pulsaciones: Int, a: PulsacionAuriculares) {
        accionesAuriculares = accionesAuriculares.toMutableList().also { it[pulsaciones - 1] = a }
        prefs.edit().putString("auriculares_$pulsaciones", a.name).apply()
    }
    fun fijarLetraNetease(v: Boolean) { letraNetease = v; prefs.edit().putBoolean("letra_netease", v).apply() }

    fun fijarTema(v: ModoTema) { tema = v; prefs.edit().putString("tema", v.name).apply() }
    fun fijarAmoled(v: Boolean) { amoled = v; prefs.edit().putBoolean("amoled", v).apply() }
    fun fijarColorDinamico(v: Boolean) { colorDinamico = v; prefs.edit().putBoolean("color_dinamico", v).apply() }
    fun fijarTamanoUi(v: Float) { tamanoUi = v.coerceIn(0.8f, 1.3f); prefs.edit().putFloat("tamano_ui", tamanoUi).apply() }
    fun fijarVelocidadAnim(v: Float) { velocidadAnim = v.coerceIn(0.5f, 2f); prefs.edit().putFloat("velocidad_anim", velocidadAnim).apply() }
    fun fijarFuenteSistema(v: Boolean) { fuenteSistema = v; prefs.edit().putBoolean("fuente_sistema", v).apply() }
    fun fijarDesenfoque(v: Boolean) { desenfoque = v; prefs.edit().putBoolean("desenfoque", v).apply() }
    /** Cristal: el contenido se difumina poco a poco al pasar bajo la barra superior (Android 12+). */
    var desenfoqueArriba by mutableStateOf(true); private set
    fun fijarDesenfoqueArriba(v: Boolean) { desenfoqueArriba = v; prefs.edit().putBoolean("desenfoque_borde_arriba", v).apply() }
    /** Cristal: el contenido se difumina poco a poco al pasar bajo la barra de pestañas (Android 12+). */
    var desenfoqueAbajo by mutableStateOf(true); private set
    fun fijarDesenfoqueAbajo(v: Boolean) { desenfoqueAbajo = v; prefs.edit().putBoolean("desenfoque_borde_abajo", v).apply() }
    fun fijarEnInicio(s: SeccionInicio, visible: Boolean) {
        inicioOcultas = if (visible) inicioOcultas - s else inicioOcultas + s
        prefs.edit().putStringSet("inicio_ocultas", inicioOcultas.mapTo(HashSet()) { it.name }).apply()
    }
    fun fijarMismasCanciones(v: Boolean) { mismasCanciones = v; prefs.edit().putBoolean("mismas_canciones", v).apply() }
    fun fijarCopiarAlMovil(v: Boolean) { copiarAlMovil = v; prefs.edit().putBoolean("copiar_al_movil", v).apply() }
    fun fijarAceptarCopias(v: Boolean) { aceptarCopias = v; prefs.edit().putBoolean("aceptar_copias", v).apply() }
    fun fijarConectarSolo(v: Boolean) { conectarSolo = v; prefs.edit().putBoolean("conectar_solo", v).apply() }
    fun fijarEscaneoAutomatico(v: Boolean) { escaneoAutomatico = v; prefs.edit().putBoolean("escaneo_auto", v).apply() }
    fun fijarAnalisisAlCargar(contexto: Context, v: Boolean) {
        analisisAlCargar = v
        prefs.edit().putBoolean("analisis_al_cargar", v).apply()
        dev.arranque.musica.trabajo.AnalisisBiblioteca.programar(contexto, v)
    }
    fun fijarLetraTamano(v: Float) { letraTamano = v.coerceIn(0.8f, 1.8f); prefs.edit().putFloat("letra_tamano", letraTamano).apply() }
    fun fijarLetraDesfase(v: Long) { letraDesfaseMs = v.coerceIn(-5000L, 5000L); prefs.edit().putLong("letra_desfase", letraDesfaseMs).apply() }
    fun fijarPantallaEncendidaLetra(v: Boolean) { pantallaEncendidaLetra = v; prefs.edit().putBoolean("letra_pantalla", v).apply() }
    fun fijarColorSegunCancion(v: Boolean) { colorSegunCancion = v; prefs.edit().putBoolean("color_cancion", v).apply() }
    fun fijarLetraAutomatica(v: Boolean) { letraAutomatica = v; prefs.edit().putBoolean("letra_auto", v).apply() }
    fun fijarMostrarVelocidad(v: Boolean) { mostrarVelocidad = v; prefs.edit().putBoolean("mostrar_velocidad", v).apply() }
    fun fijarMostrarBucle(v: Boolean) { mostrarBucle = v; prefs.edit().putBoolean("mostrar_bucle", v).apply() }
    fun fijarAleatorioInteligente(v: Boolean) { aleatorioInteligente = v; prefs.edit().putBoolean("aleatorio_inteligente", v).apply() }
    fun fijarEqPro(v: Boolean) { eqPro = v; prefs.edit().putBoolean("eq_pro", v).apply() }
    fun fijarFotosArtistas(v: Boolean) { fotosArtistas = v; prefs.edit().putBoolean("fotos_artistas", v).apply() }
    fun fijarVibracion(v: Boolean) { vibracion = v; prefs.edit().putBoolean("vibracion", v).apply() }
    fun fijarAnimaciones(v: Boolean) { animaciones = v; prefs.edit().putBoolean("animaciones", v).apply() }
    fun fijarAnimacion(a: Animacion, activa: Boolean) {
        animacionesApagadas = if (activa) animacionesApagadas - a else animacionesApagadas + a
        prefs.edit().putStringSet("animaciones_apagadas", animacionesApagadas.map { it.name }.toSet()).apply()
    }
    /** Enciende o apaga de golpe todas las de un apartado. */
    fun fijarGrupo(g: GrupoAnimacion, activas: Boolean) {
        val del = Animacion.entries.filter { it.grupo == g }.toSet()
        animacionesApagadas = if (activas) animacionesApagadas - del else animacionesApagadas + del
        prefs.edit().putStringSet("animaciones_apagadas", animacionesApagadas.map { it.name }.toSet()).apply()
    }
    fun fijarVistaCanciones(v: VistaCanciones) { vistaCanciones = v; prefs.edit().putString("vista_canciones", v.name).apply() }
}
