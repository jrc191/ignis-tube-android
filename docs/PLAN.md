# Plan de Ignis Tube

Ignis Tube es un cliente de YouTube Music para Android al estilo de
[Metrolist](https://github.com/MetrolistGroup/Metrolist), **con la interfaz de
[Ignis Música](https://github.com/jrc191/ignis-music-android)**. Es una app distinta, con su propio repo e
`applicationId` (`dev.arranque.tube`): se instala junto a Ignis Música y no cambia nada de ella.

## Viabilidad

- Ignis Música y Metrolist son GPL-3.0, Kotlin, Jetpack Compose y Media3: la licencia y la tecnología encajan.
- Metrolist delega todo lo de YouTube (búsqueda, catálogo, cuenta, extracción de streams, descifrado de firmas,
  tokens) en [InnerTubeX](https://github.com/MetrolistGroup/innertubex) (GPL-3.0, publicado en JitPack) y
  [QuackJS](https://github.com/MetrolistGroup/quackjs). Se usan como **dependencia**; no se copia código de Metrolist.
- La interfaz no cambia: las canciones de YouTube son `Cancion` con otra uri, así que listas, reproductor, cola,
  tema, animaciones y widgets sirven tal cual.

## Decisiones

1. **Repo aparte que parte del historial de Ignis Música.** El remoto `ignis` apunta a `ignis-music-android`; sus
   mejoras de interfaz se traen con `git fetch --no-tags ignis && git merge ignis/main`.
2. **El código conserva el paquete `dev.arranque.musica`** (y el `namespace` de Gradle). Solo cambian el
   `applicationId`, el nombre y lo que se publica. Renombrar paquetes haría que cada merge desde Ignis chocara en
   todos los archivos. Lo nuevo va en paquetes y módulos propios (`:enlinea`) para que no se pisen.
3. **El origen se deduce de la uri.** `yt://<videoId>` es YouTube; cualquier otra (`content://`, `file://`) es local.
   `Cancion.origen` lo calcula, sin columna nueva en SQLite ni cambios en la copia de seguridad.
4. **El stream se resuelve al reproducir**, no al guardar: los enlaces de YouTube caducan. El motor recibe `yt://…` y
   un `DataSource` lo convierte en el enlace real, con caché en disco y precarga de la siguiente.
5. El procesado de audio (EQ, ReplayGain, limitador, fundido) trabaja sobre PCM y vale igual para streams. El análisis
   de tempo/tonalidad (mezcla DJ, Descubrir) solo se hace sobre canciones descargadas o en caché.
6. La biblioteca local de Ignis se mantiene: Ignis Tube reproduce también archivos del móvil.

## Arquitectura

| Pieza | Cambio |
|---|---|
| `nucleo` | `Origen`, `UriEnLinea` y `Cancion.origen` (F0). Interfaces `CatalogoEnLinea` y `CuentaEnLinea` (F1). |
| `:enlinea` (nuevo, F1) | Implementa esas interfaces con InnerTubeX y traduce sus modelos a los de Ignis. |
| `motor` | `MotorMusica.item()`: las uri `yt://` pasan por un `ResolvingDataSource` + `SimpleCache`. |
| `reproductor` | Reutiliza las pantallas. Añade búsqueda en línea, explorar, inicio de sesión y descargas con los componentes existentes. |

## Fases

| Fase | Contenido | Listo cuando |
|---|---|---|
| **F0 · Base** | Repo, identidad propia (`dev.arranque.tube`, «Ignis Tube», nombres de APK y releases), `Cancion.origen` y `UriEnLinea` con pruebas. | Compila, se instala junto a Ignis Música y se comporta como ella. |
| **F1 · Reproducir sin cuenta** | Módulo `:enlinea`, JitPack (solo InnerTubeX y QuackJS), búsqueda con sugerencias, resolución del stream, reproducción, notificación. Recuperación de errores (403, enlaces caducados, cambio de cliente) siguiendo `docs/playback.md` de Metrolist. Revisar lo que abre la uri con `ContentResolver` (portadas, etiquetas, análisis, servidor de la tele) para que compruebe `Cancion.origen`. | Buscar → suena → se puede avanzar o retroceder, también con la pantalla apagada. |
| **F2 · Catálogo** | Álbum, artista, lista de YouTube con las tarjetas de Ignis; radio al acabar la cola; Inicio con estanterías de YouTube junto a los mixes locales. | |
| **F3 · Cuenta** | Inicio de sesión por WebView, cookies cifradas; me gusta, listas y biblioteca sincronizadas; historial. | |
| **F4 · Sin conexión** | Descargas; canciones de YouTube en listas, copia de seguridad y estadísticas; análisis sobre lo descargado. | |
| **F5 · Extras** (opcional) | Más fuentes de letras y traducción, scrobbling (Last.fm/ListenBrainz), Discord, importar listas, vídeo, Cast, Listen Together. | |
| **F6 · Publicación** | Textos propios (privacidad en Ajustes, Recap, compartir), icono, secretos de firma, aviso legal. | |

Estimación (una persona): F0–F2, 3–5 semanas; hasta F4, 8–12.

## Tareas en curso

### A · Página de artista unificada (local + YouTube Music)

Desde la biblioteca, el reproductor, el menú de una canción o Explorar, un artista abre **una sola página** con todo lo
que se puede escuchar de él.

- **Cabecera**: la de `DetalleColeccion` con `esArtista`. La foto sale de la biblioteca; si no hay canciones locales, de
  YouTube Music.
- **Secciones**: «En tu biblioteca» (las locales, como hasta ahora), «Populares en YouTube Music» (las top songs de su
  página de InnerTube) y las secciones de álbumes y singles de YouTube como tarjetas, con el título que da YouTube.
  Mientras no haya página de álbum, pulsar una tarjeta busca «álbum artista» en Explorar.
- **Búsqueda**: `searchPage(nombre, SearchFilter.ARTISTS)` y el primer resultado cuyo nombre normalizado coincide; luego
  `artistPage(browseId)`. Si ninguno coincide, solo la parte local y un enlace «Buscar en YouTube Music».
- **Qué sección es qué**: los títulos de InnerTube vienen traducidos, así que se clasifican por el tipo de elemento: la
  primera sección con canciones son las populares; las que tienen álbumes, tarjetas.
- **Normalizar** (en `:nucleo`, con pruebas): minúsculas, sin acentos ni signos, sin «feat./ft./featuring» ni lo que
  va detrás, espacios colapsados.
- **Sin duplicados** (en `:nucleo`, con pruebas): una canción de YouTube se oculta si alguna local tiene el mismo título
  normalizado (sin «(feat. …)»), algún artista en común y una duración a ±3 s. Si una de las dos no tiene duración, basta
  con título y artista.
- **Reproducir todo y Aleatorio**: una sola cola con las locales y, detrás, las populares de YouTube que quedan.
- **Carga**: lo local se ve al instante; lo de YouTube carga debajo con indicador, error y «Reintentar». El artista se
  guarda en memoria (por nombre normalizado) mientras la app está abierta.
- **Enlaces**: `irAlArtistaDe` y el menú de las canciones de YouTube («Ir al artista», antes «Buscar más de…») abren
  esta página, no Explorar.
- **Interfaz**: `CatalogoEnLinea.artista(nombre): ArtistaEnLinea?` con `ArtistaEnLinea` y `AlbumEnLinea` en `:nucleo`,
  sin tipos de InnerTubeX. La pantalla va en `tube/PaginaArtista.kt`; de `Pantallas.kt` solo cambia la rama del
  destino y `DetalleColeccion` pasa a `internal` con dos parámetros opcionales (cola completa y secciones extra).

### B · Ahorro de datos y «Solo con Wi-Fi»

Dos interruptores independientes, apagados por defecto, en una sección nueva de Ajustes: «YouTube Music».

- **Política de red** en `:nucleo`: `interface PoliticaRed { val ahorro: Boolean; fun permitida(): Boolean }` y la
  excepción `RedNoPermitida` (un `IOException` con el mensaje en español). La decisión (`ReglasRed`) es pura y tiene
  pruebas: con «Solo con Wi-Fi», hace falta red y que no sea de pago por uso.
- **La app** lee la red con `ConnectivityManager` (`NET_CAPABILITY_NOT_METERED` de la red activa; un punto de acceso del
  móvil cuenta como de pago) y la inyecta en `FuentesEnLinea.politica` y `YouTubeMusic.politica`.
- **Quién pregunta**: `ClienteYouTube` antes de cada búsqueda, artista o extracción; `DatosEnLinea` antes de resolver
  el audio y antes de cada trozo; `MiniaturasEnLinea` antes de cada miniatura.
- **Ahorro de datos**:
  - Audio: InnerTubeX deja elegir calidad (`AudioQuality.LOW` en `extract`, el formato de menos bitrate, mejor mp4).
    No hace falta filtrar a mano. La caché de enlaces resueltos distingue la calidad.
  - Miniaturas `=w226-h226` en lugar de `=w544-h544` (función pura en `:nucleo`, con pruebas).
  - Sin carga anticipada: el reproductor no guarda más de 20 s por delante mientras suena una canción de YouTube, así
    que la siguiente solo empieza a pedirse al final, lo justo para el fundido. Sin preescucha de transiciones ni de
    fragmentos si alguna de las canciones es de YouTube.
  - El fundido cruzado sigue funcionando (el segundo reproductor se prepara 4 s antes, como siempre).
- **Solo con Wi-Fi** (en red de pago por uso o sin red):
  - Explorar muestra un estado vacío con un botón a los ajustes de YouTube Music.
  - La página de artista enseña solo lo local.
  - Cola: al llegar a una canción de YouTube se salta a la siguiente local con un aviso; si no queda ninguna, pausa.
  - A mitad de canción: lo que ya está en memoria sigue sonando; al acabarse, pausa con un aviso. La decisión entre
    saltar y pausar (`ReglasRed.alFallar`) va en `:nucleo` con pruebas.

### D · App de Google TV (`:tele`)

Ignis Música solo tiene la parte del móvil («Compartir con la tele»: servidor, emparejamiento y contrato v1 en
`nucleo/red`); la app de la tele no existía. Ignis Tube la hace **con el mismo código que la del móvil**: mismas
pantallas, estética y funciones, en horizontal (la app ya pone las pestañas en un lateral en apaisado).

- **Módulo `:tele`**, APK aparte: `dev.arranque.tube.tele` («Ignis Tube TV»), y de prueba `dev.arranque.tube.tele.prueba`
  («Tube TV Prueba»). No tiene código propio: compila las fuentes y recursos de `:reproductor` con su manifiesto
  (lanzador y banner de Google TV, sin widgets, mini controlador ni «Compartir con la tele»). Lleva arm64 y armeabi-v7a
  (muchas teles, como el Chromecast con Google TV, son de 32 bits). Una primera versión con interfaz propia se descartó:
  no se parecía a la del móvil.
- **Lo propio de la tele** vive en el código compartido, paquete `dev.arranque.musica.tele`, y solo se activa si el
  paquete es `dev.arranque.tube.tele…` (`Tele.activa`); en el móvil no hace nada.
- **La biblioteca sale del móvil emparejado**: `FuenteRemota` (en `data`) hace que `RepositorioSqlite` guarde sus
  canciones en la base como si fueran locales, así todo (álbumes, artistas, mixes, estadísticas, Descubrir, cola,
  YouTube Music) funciona igual. La sincronización (la de siempre, cada pocos minutos) pide `?desde=rev` y luego copia las
  listas y las transiciones del móvil. Letras, análisis y portadas se piden al móvil al momento; el análisis en segundo
  plano no se ejecuta en la tele. El audio se pide con el token (`FuentesEnLinea.cabeceras`).
- **Emparejar**: «Tu móvil» sustituye a «Librería local» y a las carpetas. Un único buscador NSD para toda la app (con
  dos, Android rechazaba una de las resoluciones y el móvil no aparecía) que reintenta si falla; también por IP.
- **Mando**: en la tele lo enfocado se aclara y lleva un borde del color de acento (`IndicacionFoco`), en toda la app.
- Las reglas puras (dirección del móvil, código, sincronización) van en `:nucleo` con pruebas.
- **CI**: compila `:tele`, sube `IgnisTubeTV-prueba-N-optimizada` y deja el APK en la pre-release `tele-prueba`.
- Fuera por ahora: seguir sonando tras salir de la app en todas las teles y la publicación de la tele (F6).

### E · Página de artista nueva y seguir artistas

- **Página de artista** como la de las apps de música de referencia: cabecera a pantalla completa con el banner de
  YouTube Music (o su foto, o la portada local), nombre y oyentes; barra flotante (atrás, compartir, más opciones) que se
  rellena al bajar; botones Aleatorio, Reproducir y la estrella de seguir. Debajo: último lanzamiento (el de año más alto),
  «Populares» en páginas de 5 con puntos (si una ya está en la biblioteca, suena el archivo y lleva una carpeta), «En tu
  biblioteca», cada sección de discos con su título de YouTube (el número solo si se ven todos; si no, «→» abre la lista
  completa) y artistas parecidos.
- **Tipo y pistas de un disco** solo vienen en su página: se piden al aparecer cada tarjeta y se guardan en memoria;
  con ahorro de datos, no (solo el año). Pulsar un disco abre su página (`Destino.DiscoEnLinea`).
- **Seguir artistas** (sin cuenta, en el móvil): modo seguidor (sus canciones primero en las búsquedas; «Tus artistas» y
  sus novedades en Explorar) y modo fan (además, WorkManager cada 6 h comprueba sus discos y avisa de los nuevos; con
  «Solo con Wi-Fi», solo con red sin coste). Al seguir, lo publicado hasta entonces cuenta como visto.
- Las reglas (último lanzamiento, tipo, «EP · 2026 · 5 pistas», páginas, prioridad, novedades) van en `:nucleo` con pruebas.

### F · Inicio con radios y listas, guardar como lista y listas sin conexión

- **Inicio**: tras los mixes, «Radios para ti» (de los más escuchados en las estadísticas y de los seguidos; la radio de
  un artista es su canción más popular y su radio de YouTube Music), «Radios de artistas parecidos» (por turnos entre los
  parecidos de cada uno) y «Listas actuales» (las listas de la portada de YouTube Music). También sin música local.
- **Canciones de YouTube en listas**: se guardan en la tabla `canciones` con la carpeta `youtube:`, que la biblioteca no
  enseña (ni limpia ni vacía). «Guardar como lista» (mixes, radios y listas de YouTube) crea una lista normal con un
  nombre libre propuesto; «Añadir a listas…» también en las canciones de YouTube.
- **Sin conexión**: `PoliticaRed.disponible()` (red y permiso). Si no, `DetalleColeccion` atenúa las de YouTube y el
  motor las salta al llegar a ellas (o pausa si ya sonaba) con el aviso «Sin conexión» o «Sin Wi-Fi». «Ahorro de datos»
  no bloquea nada: solo baja la calidad.

### G · Tele con aspecto de app de tele

- Solo en la tele (`Tele.activa`), sin cambiar el resto de pantallas: `RielTele` (barra lateral de cristal, iconos que se
  despliegan con nombres al recibir el foco; abajo «Sigue escuchando» y el modo: «Con <móvil>» o «Solo en la tele») e
  `InicioTele` (fondo con la imagen de la tarjeta enfocada, su fila, título y descripción a lo grande, y filas de
  tarjetas que crecen con el foco). Inicio en la tele no lleva barra superior ni mini reproductor abajo.
- La tele funciona sola (YouTube Music) o con la biblioteca del móvil emparejado.

### H · El móvil controla la tele

- Por el canal que ya existe (la tele es cliente del móvil, con su token): la tele pide `GET /v1/mando?tele&desde&espera`
  (el servidor espera hasta 20 s a que haya órdenes) y cuenta lo que suena con `POST /v1/tele/estado` cada 3 s y tras
  cada orden. Sin servidor ni emparejamiento nuevos en la tele. Ampliación compatible del contrato v1 (`red/Mando.kt`).
- Móvil: `MandoTeles` (órdenes por tele, teles vivas si avisaron hace menos de 12 s) y `EnTele` (a qué tele se manda).
  Con una tele elegida, `ReproductorViewModel` manda reproducir, pausa, siguiente, anterior y buscar a la tele.
  `BarraTele`, encima del mini reproductor: «Reproducir en <tele>» o el mando de lo que suena allí y «Móvil».
- Tele: `MandoTele` ejecuta las órdenes con el motor (las del móvil por su id; las de YouTube, por su videoId). Al
  arrancar no repite órdenes viejas. Hace falta la app de la tele abierta y el móvil compartiendo.

### I · Actualizarse desde la app y CI más barata

- Las versiones se publican en un repo público aparte, `jrc191/ignis-tube-versiones` (solo APK): el del código es
  privado y GitHub no deja leer sus releases sin sesión. La CI escribe allí con el secreto `TOKEN_VERSIONES` (un token de
  grano fino con «Contents: read and write» solo en ese repo); sin él, en las pre-releases de este repo.
- Canal de pruebas: pre-releases `movil-prueba` y `tele-prueba`, con un solo APK numerado con la ejecución
  (`IgnisTube-prueba-37.apk`); el versionCode de los APK de prueba es ese número (`-PcodigoVersion`). Canal estable: las
  releases `vX.Y.Z` (release.yml publica también el APK de la tele). `Versiones.pruebaNueva` y `apkPara` eligen el APK.
- La app descarga el APK a la caché («compartir», la del FileProvider) y abre el instalador de Android
  (`REQUEST_INSTALL_PACKAGES`); la primera vez hay que permitir instalar apps desconocidas a Ignis Tube.
- CI: un solo trabajo (commits, pruebas y los dos APK optimizados), sin APK de depuración ni artefactos, y sin compilar
  si solo cambian `.md` o `docs/`. El APK de prueba de la tele solo lleva armeabi-v7a. El tiempo que queda es sobre todo
  R8 y compilar el código dos veces (móvil y tele).

## Riesgos

- **YouTube cambia a menudo** (firmas, tokens anti-bot): hay que seguir las versiones de InnerTubeX, que Metrolist fija
  por commit. Es mantenimiento continuo.
- **Fundido y gapless con streams** dependen de precargar bien la siguiente: probar en móviles reales.
- **Tamaño**: InnerTubeX y QuackJS añaden peso; revisar reglas de R8.
- **Merges desde Ignis**: cuanto más se toque el código heredado, más conflictos. Lo nuevo, en archivos nuevos.

## Estado

- [x] F0 · Base
- [ ] F1 · Reproducir sin cuenta: hecho buscar, reproducir, portadas (también en la notificación), ahorro de datos y
  «Solo con Wi-Fi» (tarea B); probado en un móvil (suena, con letras). La caché de audio en disco (`CacheAudio`) guarda las canciones enteras.
- [ ] F2 · Catálogo: hechas la pestaña Explorar (buscador, recientes, sugerencias, menú de las canciones de YouTube),
  la página de artista unificada (tarea A), la radio al acabar la cola y el Inicio sin biblioteca que lleva a
  Explorar. Falta el contenido de Explorar (inicio de YouTube Music) y las páginas de álbum y lista.
- [ ] F3 · Cuenta
- [ ] F4 · Sin conexión
- [ ] F5 · Extras
- [ ] F6 · Publicación
