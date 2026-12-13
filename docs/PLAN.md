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

## Riesgos

- **YouTube cambia a menudo** (firmas, tokens anti-bot): hay que seguir las versiones de InnerTubeX, que Metrolist fija
  por commit. Es mantenimiento continuo.
- **Fundido y gapless con streams** dependen de precargar bien la siguiente: probar en móviles reales.
- **Tamaño**: InnerTubeX y QuackJS añaden peso; revisar reglas de R8.
- **Merges desde Ignis**: cuanto más se toque el código heredado, más conflictos. Lo nuevo, en archivos nuevos.

## Estado

- [x] F0 · Base
- [ ] F1 · Reproducir sin cuenta: hecho buscar, reproducir y portadas; probado en un móvil (suena, con letras). Falta
  la portada en la notificación y la caché en disco. Las sugerencias al escribir pasan a F2.
- [ ] F2 · Catálogo: hecha la pestaña Explorar (buscador, recientes, menú de las canciones de YouTube). Falta su
  contenido (inicio de YouTube Music), la radio y las páginas de álbum, artista y lista.
- [ ] F3 · Cuenta
- [ ] F4 · Sin conexión
- [ ] F5 · Extras
- [ ] F6 · Publicación
