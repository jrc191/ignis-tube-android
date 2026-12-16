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
`nucleo/red`); la app de la tele no existía. Ignis Tube la hace en un módulo nuevo.

- **Módulo `:tele`**, APK aparte: `dev.arranque.tube.tele` («Ignis Tube TV»), y de prueba `dev.arranque.tube.tele.prueba`
  («Tube TV Prueba»). Paquete del código `dev.arranque.musica.tele`. Reutiliza `:nucleo`, `:motor` y `:enlinea`; no
  depende de `:reproductor`. Lleva arm64 y armeabi-v7a (muchas teles, como el Chromecast con Google TV, son de 32 bits).
- **Con el móvil** (contrato v1, sin cambiarlo): busca el servicio `_ignismusica._tcp` por NSD o se conecta por IP; se
  empareja con el código de 6 dígitos que enseña el móvil y guarda el token. Sincroniza la biblioteca (`?desde=rev`:
  si no cambió no se descarga otra vez), las listas y las transiciones; pide al momento las portadas, las letras y el
  análisis (fin del sonido, tempo y tonalidad para las mezclas). La última biblioteca se guarda para verse al abrir. Si
  el móvil cambia de IP se vuelve a encontrar por su id.
- **Audio**: el mismo `MotorMusica` (ecualizador, fundido, mezclas con las transiciones del móvil). El audio del móvil
  se pide con el token: `FuentesEnLinea.cabeceras` añade `Authorization` a las uri http. Una `MediaSession` en la
  actividad atiende el mando y el Asistente.
- **YouTube Music** directamente en la tele (Explorar y artista), sin cuenta y sin pasar por el móvil.
- **Interfaz** Compose pensada para el mando (foco visible, sin gestos): Biblioteca (canciones, álbumes, artistas,
  listas), Explorar, Reproduciendo (portada, controles y letra sincronizada) y Ajustes (móvil emparejado, sincronizar,
  olvidar, fundido). Artista con lo del móvil y lo de YouTube, sin duplicados.
- Las reglas puras (dirección del móvil, código, aplicar la sincronización) van en `:nucleo` con pruebas.
- **CI**: compila `:tele` y sube `IgnisTubeTV-prueba-N-optimizada`. La publicación de la tele queda para F6.
- Fuera por ahora: letras de las canciones de YouTube en la tele (las buscadores de letras viven en `:reproductor`),
  estadísticas de lo escuchado en la tele y reproducir en segundo plano al salir de la app.

## Riesgos

- **YouTube cambia a menudo** (firmas, tokens anti-bot): hay que seguir las versiones de InnerTubeX, que Metrolist fija
  por commit. Es mantenimiento continuo.
- **Fundido y gapless con streams** dependen de precargar bien la siguiente: probar en móviles reales.
- **Tamaño**: InnerTubeX y QuackJS añaden peso; revisar reglas de R8.
- **Merges desde Ignis**: cuanto más se toque el código heredado, más conflictos. Lo nuevo, en archivos nuevos.

## Estado

- [x] F0 · Base
- [ ] F1 · Reproducir sin cuenta: hecho buscar, reproducir, portadas (también en la notificación), ahorro de datos y
  «Solo con Wi-Fi» (tarea B); probado en un móvil (suena, con letras). Falta la caché de audio en disco.
- [ ] F2 · Catálogo: hechas la pestaña Explorar (buscador, recientes, sugerencias, menú de las canciones de YouTube),
  la página de artista unificada (tarea A), la radio al acabar la cola y el Inicio sin biblioteca que lleva a
  Explorar. Falta el contenido de Explorar (inicio de YouTube Music) y las páginas de álbum y lista.
- [ ] F3 · Cuenta
- [ ] F4 · Sin conexión
- [ ] F5 · Extras
- [ ] F6 · Publicación
