# Changelog

Todos los cambios relevantes de Ignis Música para Android.
El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[Versionado Semántico](https://semver.org/lang/es/).

## [Sin publicar]

### Añadido

- **Temporizador por canciones**: además de por tiempo o al acabar la canción, ahora se puede parar la música al
  acabar 2, 3, 5 o 10 canciones, contando la que suena. El temporizador muestra cuántas quedan.
- **Marcadores dentro de una canción**: desde el menú del reproductor, «Añadir marcador» guarda el punto que suena y
  «Marcadores de esta canción» los lista para saltar a cualquiera o quitarlo. Se ven como puntos bajo la barra de
  progreso. Útil en sesiones de DJ, podcasts y audiolibros.
- **Botón de los auriculares con varias pulsaciones** (Ajustes → Sonido): una, dos o tres pulsaciones seguidas del
  botón de los auriculares, con cable o Bluetooth, hacen lo que elijas: reproducir o pausar, siguiente, anterior,
  adelantar o atrasar 10 s, o nada. Por defecto, pausa, siguiente y anterior.
- **Ecualizador por salida** (Ecualizador → «Uno por cada salida»): el altavoz del móvil, los auriculares con cable,
  el Bluetooth y el USB guardan cada uno su ecualizador, preamplificación, balance y mono, y se cambia solo al
  conectar o desconectar unos u otros.
- **Explorar por carpetas** (Biblioteca → Carpetas): la música tal como está en el almacenamiento, carpeta a carpeta,
  con sus subcarpetas primero y las canciones sueltas después. «Reproducir» y «Aleatorio» incluyen todo lo que hay
  dentro, y cada subcarpeta se puede reproducir con su botón sin abrirla.
- **Sincronizar la letra a mano** (menú del reproductor → «Sincronizar la letra»): mientras suena la canción, se
  pulsa «Marcar» al empezar cada verso. Se puede volver 5 s atrás, deshacer el último, tocar un verso para retocarlo
  y quitar un tiempo. Los versos sin marcar se reparten solos y se guarda como letra LRC. Con una letra ya
  sincronizada, sirve para ajustar sus tiempos.
- **Escribir la letra y sincronizarla en la misma pantalla**: «Escribir letra» ya no es un cuadro pequeño. Tiene
  botón «Pegar», separa el texto en versos solo (quita las líneas vacías y los encabezados como «[Coro]» de Genius) y
  con «Sincronizar N versos» se pasa directamente a marcarlos. Se puede volver a editar el texto sin perder los
  tiempos de los versos que no cambian, o guardar la letra sin sincronizar.
- **Varias colas** (hasta 10, como en Musicolet): en la cola del reproductor aparecen en fila. Tocar otra la pone a
  sonar donde se quedó, con su canción y su posición; tocar la activa permite renombrarla o borrarla. «Nueva» empieza
  otra cola con la canción que suena, sin cortarla, y el menú de cada canción tiene «Reproducir en una cola nueva».

- **Historial por días** (Inicio → «Historial», o desde Estadísticas): lo que has escuchado agrupado en «Hoy»,
  «Ayer», «Esta semana», «Este mes» y «Antes», con la hora a la que sonó cada canción y cuántas veces. Se puede
  reproducir un bloque entero o empezar desde cualquier canción.
- **Favorito y repetir en la notificación y la pantalla de bloqueo**: el corazón marca o quita la canción de
  favoritas sin abrir la app, y el botón de repetir pasa por «no», «todo» y «una». Los iconos siguen el estado real.
- **Efectos de sonido** (Ecualizador → «Efectos»): refuerzo de graves de hasta +12 dB que deja margen para no
  saturar, «Espacio» para abrir el estéreo y «Crossfeed» para auriculares (cada lado oye algo del otro, como con
  altavoces). Funcionan con el ecualizador apagado y se guardan con cada salida.
- **Avisos de nuevas versiones** (Ajustes → Novedades, apagado de serie): una vez al día mira las versiones
  publicadas en GitHub y, si hay una nueva, enseña sus novedades, el tamaño del APK y un botón para descargarlo.
  Se puede omitir una versión o comprobar a mano. No envía ningún dato del móvil.
- **Bordes desenfocados en Cristal**: las listas se difuminan poco a poco al pasar bajo la barra superior y bajo la
  de pestañas, en vez de cortarse en seco (Android 12+). Cada borde se activa por separado en Apariencia → Vidrio.
- **Entradas desenfocadas y muelles en Cristal**: los títulos de las pantallas, la canción del reproductor y la letra
  aparecen saliendo de un ligero desenfoque, y las hojas y los diálogos se abren con un rebote corto. Cada efecto se
  puede apagar en Ajustes → Animaciones.
- **Fondo en movimiento en el reproductor**: la portada difuminada del fondo deriva despacio y, en Android 13+, ondula
  como vista a través de una lente de agua. Se apaga en Ajustes → Animaciones → «Fondo en movimiento».
- **Widget «tira» 4×1**: una fila baja con portada, título, artista y controles. Con el estilo Cristal es de vidrio
  esmerilado con los colores de la portada; mientras no se elija un estilo de widget, todos siguen el de la app.

### Cambiado

- **Estilo Cristal más coherente en toda la app**: diálogos y hojas de vidrio (desenfocan lo que queda detrás en
  Android 12 o superior), menús translúcidos con una ✓ en la opción elegida, botones en cápsula tintada, campos de
  texto rellenos sin borde, deslizadores finos con el punto blanco y barras de progreso redondeadas. La hoja de
  opciones de una canción agrupa las acciones en tarjetas (cola, ir a, reproducción, letra y archivo) con los iconos
  en gris. En Cristal el texto lleva un espaciado entre letras más ajustado, como en iOS (el de Material deja las
  palabras sueltas con la fuente Inter), y las hojas van casi opacas para que se lean bien sobre cualquier portada.
  Material no cambia.
- La velocidad de reproducción y la sincronización de la letra tienen icono propio (antes compartían el del
  temporizador).
- La vista «Por carpeta» de Canciones agrupa por la carpeta donde está cada canción (con su ruta debajo), no solo
  por la carpeta elegida.

## [0.4.0-beta.1] - 2026-12-13

### Añadido

- En el reproductor, al pulsar el nombre del artista se abre su página. Si la canción es de varios artistas, se
  elige a cuál ir.
- **Letra en la notificación y en el widget**: el verso que suena sale en la notificación, en los controles de la
  pantalla de bloqueo (y en el coche por Bluetooth) en lugar del artista, y en el widget grande. Se apaga en Ajustes →
  Letra.
- **Letra palabra a palabra**: si la letra trae el tiempo de cada palabra (LRC mejorado, `<mm:ss.xx>`), en el verso que
  suena se iluminan una a una mientras se cantan. Antes esas marcas salían tal cual en el texto. Se apaga en Ajustes →
  Letra.
- **Parar al quitar la app de recientes** (Ajustes → Sonido, apagado por defecto): al deslizar Ignis fuera de la lista
  de apps recientes, la música se para.
- **Estilo Cristal** (Ajustes → Apariencia → Estilo de la aplicación), una alternativa a Material: fondo negro puro (o
  gris claro en tema claro), títulos grandes, barra de pestañas flotante de vidrio desenfocado, botones redondos,
  ajustes en tarjetas agrupadas, selector de tema segmentado e interruptores verdes. Con «Transparencia del vidrio» se
  elige cuánto se ve lo de detrás (el desenfoque necesita Android 12 o posterior). Al bajar por una lista, la barra
  se pliega en dos círculos (la pestaña actual y la búsqueda) y vuelve a abrirse al subir o al tocarla.
  En horizontal, la barra lateral es la misma píldora de vidrio en vertical, y el mini reproductor también es de
  vidrio.
- **Color de acento** a elegir en Ajustes → Apariencia, en los dos estilos: el predeterminado o uno de siete colores.
- **NetEase Cloud Music como fuente de letras** de respaldo: si LRCLIB no tiene la letra con tiempos, se busca ahí
  (mucha música latina y urbana sincronizada) antes de lyrics.ovh. Se envían solo el título y el artista, y se apaga en
  Ajustes → Letra.

### Cambiado

- Los versos largos ya no se cortan con «…» en la notificación, la pantalla de bloqueo y el widget: se parten en trozos
  que caben y va saliendo el que se está cantando (palabra a palabra si el LRC trae esos tiempos).
- La búsqueda de letras se queda con la primera fuente que la tenga sincronizada; si ninguna, con el texto sin tiempos.

### Corregido

- Al abrir la búsqueda sale el teclado directamente, y el texto de ayuda del campo ya no se corta en dos líneas.
- Colores que no eran los de la app: los avisos de abajo («Deshacer», «Lista creada»…) salían en lavanda y morado, y
  algunos botones («Aleatorio», «Descubrir canciones», «Reproducir mezclada») y barras de progreso, en gris morado.
  Ahora usan los colores del tema, también con el color dinámico o el de la canción.
- Hojas inferiores, menús desplegables y avisos con el mismo fondo y esquinas redondeadas en toda la app.
- La notificación de reproducción lleva el icono de Ignis en lugar del genérico, y la de «Compartir con la tele», el
  color de la app.
- El icono se adapta a los iconos temáticos de Android 13 o posterior.
- Al abrir la app con el tema claro o AMOLED ya no se ve un destello de otro color.
- El mini controlador flotante sigue el tema claro u oscuro de la app.

## [0.3.0-beta.1] - 2026-12-10

### Añadido

- APK también para móviles de 32 bits (`armv7`), para x86 y x86_64 (emuladores, Chromebooks y tabletas Intel/AMD) y
  uno `universal` que vale para todos. El de siempre, para casi cualquier móvil, sigue siendo el `arm64`.

## [0.2.0-beta.1] - 2026-12-10

### Añadido
- **Descubrir canciones** para una lista, con tarjetas: a la derecha (o ♥) se añade, a la izquierda (o ✕) se descarta
  y hacia arriba se salta (vuelve a salir más tarde), con botón para deshacer y contador de añadidas. Cada tarjeta
  lleva la portada difuminada de fondo y la nítida encima, como en el reproductor, y por qué sale («Más de…», «Porque
  te va el…»). Mientras se ve, suena su estribillo, cuadrado con el compás: si la letra sincronizada lo marca o tiene
  versos que se repiten, sale de ahí al momento; si no, es la parte más intensa de la canción. El análisis en segundo
  plano lo deja buscado en toda la biblioteca, y la tarjeta de detrás se prepara mientras se ve la de delante. Lo que
  sonaba antes sigue al salir. Las sugerencias parten de lo que ya tiene la lista y aprenden de cada
  tarjeta: lo que se va añadiendo atrae más de ese artista y de ese género, y lo descartado resta; también cuentan el
  álbum, la época y, con la canción analizada, el tempo y la tonalidad. Lo descartado no vuelve a salir para esa lista
  (se puede volver a ver cuando ya no queda nada). Se abre desde la lista («Descubrir canciones»), desde su menú ⋮ y,
  al añadir una canción a una lista o crear una, desde el aviso «Seguir añadiendo», que empieza por canciones
  parecidas a esa.
- Aspecto de los widgets (Ajustes → Apariencia → Widgets): sólido, cristal (transparente, con borde claro y brillo, se
  ve el fondo de pantalla a través) o cristal con portada (esmerilado con la portada desenfocada de lo que suena, en
  Android 12 o más). Los textos llevan una sombra suave para leerse sobre cualquier fondo.
- **Mezcla de las listas**: «Reproducir mezclada» en cada lista, también en los mixes automáticos («Tus favoritas»,
  «Mix de…»), toca sus canciones en el orden de una mezcla guardada (aparte del orden de la lista). La primera vez se
  analiza y se ordena por tonalidad y tempo; después suena al momento, y las canciones nuevas entran donde mejor
  encajan sin mover las colocadas a mano (si cambia más de la mitad, como en los mixes del día, se ordena de nuevo).
- **Editor de mezcla**, como el de Spotify: el orden de la mezcla se cambia arrastrando y, entre cada pareja, se ve si
  encajan y un chip abre su transición.
- **Editor de transición** a pantalla completa, como el de Spotify: las dos canciones una encima de otra con sus ondas
  por bandas (graves, medios, agudos), que se arrastran para elegir dónde se mezclan; duración en compases según el
  tempo; estilos (fundido, cambio de graves, subida, corte) y tres carriles con sus presets y curvas editables con
  puntos: volumen, EQ de graves y filtro (paso bajo o paso alto, nuevo en el motor de audio). «Escuchar» toca solo
  ese paso, con cabezal. Los cambios se guardan solos (también al salir con atrás), con «Deshacer cambios».
- **Transición automática inteligente** en las mezclas («Reproducir mezclada» y «Mezclar» en la cola): donde no se
  eligió otra, según encajen tonalidad y tempo hace un cambio de graves largo (8 compases), un fundido medio o corto, o
  un corte limpio si chocan; y si la canción acaba en silencio, la mezcla termina donde deja de sonar. Fuera de las
  mezclas sigue el fundido de Ajustes. En el editor, «Automática» enseña lo que elige y por qué. Con el pulso
  analizado, la mezcla empieza en un compás, al empezar el outro de la que se va, y la siguiente entra en su primer
  compás.
- **Tempo igualado en las mezclas** (Ajustes → Sonido, activado): mientras dos canciones suenan juntas van al mismo
  tempo para que los golpes coincidan. La que entra arranca al tempo de la que se va y las dos se deslizan juntas hasta
  el suyo, sin cambiar el tono; hasta un 8 % de diferencia (contando el doble o la mitad). Se aplica en las transiciones
  elegidas y en las automáticas, también en la preescucha, y deja hacer mezclas largas con algo más de diferencia.
- El análisis encuentra también el intro, el outro y dónde cae el «1» de cada compás. Tras actualizar, la biblioteca
  se vuelve a analizar poco a poco en segundo plano; mientras tanto se usa lo de antes.
- La copia de seguridad incluye la mezcla guardada de cada lista y de cada mix, las transiciones elegidas (estilo,
  duración, puntos y curvas) y lo descartado en «Descubrir» para cada lista. Al restaurar no pisa las de este móvil. Las copias antiguas se siguen pudiendo restaurar.
- Las canciones nuevas se analizan (tempo, tonalidad y final del sonido) nada más añadirlas, sin esperar a que el
  móvil esté cargando.
- Ajustes → «Compartir con la tele»: el móvil sirve su biblioteca en la red de casa para la futura app de Google TV.
  Se empareja con un código de 6 dígitos, se anuncia en la red (NSD), mantiene el Wi-Fi despierto mientras comparte y
  se para solo tras 30 minutos sin usarse. El audio va tal cual, sin recodificar.

- **Tu año en música** y resumen del mes pasado en formato historias (desde Estadísticas), con fragmentos de audio y
  una lista con tus canciones del periodo.
- Gráficos en las estadísticas: barras de artistas, escucha mes a mes y mapa de calor por día y hora.
- Ajustes → Apariencia → Animaciones: interruptor general, velocidad y un interruptor por cada animación.
- Atrás predictivo: la pantalla sigue al dedo al deslizar desde un lateral y el gesto se puede cancelar. También
  cierra el reproductor completo.
- Deslizamiento entre las pestañas de la barra inferior (o lateral en horizontal).
- El reproductor y el mini reproductor siguen al dedo al cerrarlos, abrirlos o cambiar de canción, y la cola se
  reordena con animación.
- El icono de reproducir se transforma en pausa (y al revés).
- Vibración en los gestos (umbral de cierre y de cambio de canción, cola, índice alfabético), que se puede apagar en
  Ajustes → Apariencia → Movimiento.
- Burbuja con la letra junto al dedo en el índice alfabético.
- Ajustes → Sonido → «Quitar el silencio del final»: pasa a la siguiente canción (o empieza la mezcla) en cuanto deja
  de sonar. Cada canción se analiza una vez y el resultado se guarda; no funciona con APE, WavPack ni DSD.
- «Mezclar» en la cola: analiza el tempo (BPM) y la tonalidad (rueda Camelot) de cada canción y reordena lo que
  queda para que cada paso a la siguiente encaje, como en una sesión de DJ. Lo que suena no se interrumpe. El tempo y
  la tonalidad de cada canción se ven en la cola.
- Ajustes → Librería local → «Análisis para mezclar»: analiza toda la biblioteca solo mientras el móvil carga (unos
  minutos cada vez), con el recuento de canciones analizadas y un botón para empezar ya.
- Editor de transiciones (menú del reproductor → «Transición con la siguiente»): para cada pareja de canciones,
  automática, fundido, cambio de graves (la siguiente entra sin graves y a mitad se intercambian) o corte, con su
  duración (2–16 s). Muestra si las dos encajan en tonalidad y tempo.

- Pruebas automáticas del dominio (curvas del fundido, rueda Camelot, orden para mezclar y análisis con audio
  sintético) que se ejecutan en GitHub Actions junto al APK de prueba de cada rama.

### Cambiado
- Más fluidez: la versión publicada va optimizada con R8 (y pesa menos); el reproductor y el mini reproductor ya no se
  redibujan enteros cuatro veces por segundo, solo la barra de progreso y el verso de la letra; y la búsqueda filtra
  fuera del hilo principal, un momento después de dejar de escribir, sin reagrupar la biblioteca con cada letra.
- El APK de prueba de cada rama incluye también la versión optimizada, que es la que sirve para juzgar la fluidez.
- Al deslizar entre pestañas, la marca de la barra inferior acompaña al dedo en lugar de saltar al pasar la
  mitad, y al tocar una pestaña lejana recorre el camino con la pantalla. Se apaga en Animaciones → «Marca de la pestaña».
- Las ondas del editor de transición salen mucho antes: el audio se decodifica varias veces más rápido (también el
  análisis y la búsqueda de estribillos), las ondas se guardan en el móvil (la segunda vez salen al momento, aunque se
  cierre la app) y, mientras se mira el editor de mezcla, se van preparando las de todas sus transiciones.
- El proyecto se divide en tres módulos: `nucleo` (dominio en Kotlin puro, con sus pruebas), `motor` (reproductor y
  procesado de audio) y `reproductor` (la app). Preparación para la app de Google TV; la app funciona igual.

- Al volver atrás, la pantalla que se va queda opaca por encima y encoge, en lugar de fundirse con la de debajo.
- El fundido entre canciones ahora las mezcla: la siguiente empieza mientras la anterior se apaga, con curvas de
  potencia constante. Si no se puede mezclar (repetir una, bucle A-B, fin de pista del temporizador, salida
  bit-perfect), se queda el fundido de antes.

### Corregido

- En la vista de lista, las letras W–Z del índice alfabético quedaban tapadas por la barra inferior.
- El año de las canciones con etiqueta ID3v2.4 (marco `TDRC`) no se leía.

## [0.1.0-beta.1] - 2026-11-27

Primera versión pública.

### Añadido

- Biblioteca por carpetas elegidas con el selector del sistema (SAF), con escaneo automático, 23 extensiones de audio
  (incluidas APE, WavPack, DSD, TTA, TAK y Musepack mediante FFmpeg) y letras `.lrc` hermanas.
- Vistas de canciones, álbumes, artistas y listas, en lista o cuadrícula, con filtros por formato.
- Edición de etiquetas dentro de la app, canciones ocultas y detector de duplicados.
- Motor Media3/ExoPlayer con procesador de audio propio: ecualizador sencillo y paramétrico (hasta 12 bandas),
  ReplayGain por pista o álbum, limitador suave, mono, balance y preamplificación.
- Gapless o fundido entre canciones, saltar silencios, velocidad 0,5×–2×, temporizador con apagado suave y salida USB
  bit-perfect (Android 14+, experimental).
- Letras sincronizadas desde archivo o en línea (LRCLIB, lyrics.ovh).
- Inicio con «Seguir escuchando», mixes del día y listas automáticas; estadísticas de escucha e imagen resumen para compartir.
- Widgets de una fila y grande; mini controlador flotante sobre apps de navegación.
- Temas claro, oscuro, AMOLED, color dinámico y acento según la portada.
- Copia de seguridad en JSON que fusiona al restaurar, e importación y exportación de listas `.m3u`.

[Sin publicar]: https://github.com/jrc191/ignis-music-android/compare/v0.4.0-beta.1...HEAD
[0.4.0-beta.1]: https://github.com/jrc191/ignis-music-android/compare/v0.3.0-beta.1...v0.4.0-beta.1
[0.3.0-beta.1]: https://github.com/jrc191/ignis-music-android/compare/v0.2.0-beta.1...v0.3.0-beta.1
[0.2.0-beta.1]: https://github.com/jrc191/ignis-music-android/compare/v0.1.0-beta.1...v0.2.0-beta.1
[0.1.0-beta.1]: https://github.com/jrc191/ignis-music-android/releases/tag/v0.1.0-beta.1
