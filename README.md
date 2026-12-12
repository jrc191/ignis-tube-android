<div align="center">

<img src="docs/icono.svg" width="112" alt="Icono de Ignis Música">

# Ignis Música

**Reproductor de música local para Android, pensado para quien tiene su biblioteca en archivos y la cuida.**
Sin cuentas, sin anuncios, sin telemetría. Tu biblioteca y lo que escuchas se quedan en tu móvil.

[![Versión](https://img.shields.io/badge/versi%C3%B3n-0.3.0--beta.1-76F265)](https://github.com/jrc191/ignis-music-android/releases)
[![Licencia: GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Media3](https://img.shields.io/badge/motor-Media3%20%2B%20FFmpeg-0E1116)

[Descargar](#descargar) · [Funciones](#funciones) · [Arquitectura](#arquitectura) · [Compilar](#compilar) · [Privacidad](#privacidad) · [Hoja de ruta](#hoja-de-ruta) · [Wiki](https://github.com/jrc191/ignis-music-android/wiki)

</div>

<p align="center">
  <img src="docs/capturas/inicio.png" width="23%" alt="Pantalla de inicio">
  <img src="docs/capturas/biblioteca.png" width="23%" alt="Biblioteca">
  <img src="docs/capturas/reproductor.png" width="23%" alt="Reproductor">
  <img src="docs/capturas/letra.png" width="23%" alt="Letra sincronizada">
</p>

---

## Por qué

La mayoría de reproductores de Android dan por hecho que escuchas en streaming. Ignis Música parte de lo contrario:
tienes tus archivos (FLAC, APE, DSD, MP3…), en las carpetas que tú eliges, y quieres oírlos bien, encontrarlos rápido y
no tener que fiarte de nadie para ello.

- **Abre lo que Android no abre.** Media3/ExoPlayer con decodificadores FFmpeg: APE, WavPack, DSD, TTA, TAK, Musepack, WMA…
- **Suena como tú quieres.** Ecualizador paramétrico de hasta 12 bandas, ReplayGain, limitador suave y salida USB *bit-perfect*.
- **Es tuyo.** La biblioteca, las listas y las estadísticas viven en una base SQLite del móvil. Internet solo se usa
  para buscar letras y fotos de artistas, y ambas cosas se pueden apagar.

## Funciones

### Biblioteca

| | |
|---|---|
| **Carpetas que eliges tú** | Se añaden con el selector del sistema (SAF), sin pedir permiso de almacenamiento completo. |
| **23 extensiones** | `flac` `alac` `wav` `aiff` `ape` `wv` `dsf` `dff` `tta` `tak` `opus` `ogg` `mp3` `aac` `m4a` `mpc` `wma` `mka` `webm`… |
| **Vistas** | Canciones, álbumes, artistas y listas; lista o cuadrícula; filtros sin pérdida / con pérdida / DSD. |
| **Artistas bien contados** | Separa colaboraciones (`feat.`, comas) sin romper nombres que llevan coma. |
| **Duplicados** | Detecta copias de la misma canción y sugiere cuál conservar (sin pérdida primero). La decisión es tuya. |
| **Edición** | Corrige etiquetas dentro de la app sin tocar el archivo original. Oculta notas de voz y tonos (< 30 s). |

### Reproducción y sonido

<img src="docs/capturas/ecualizador.png" width="30%" align="right" alt="Ecualizador paramétrico">

- **Ecualizador** en dos modos: *sencillo* (graves, medios, agudos y 9 presets) y *pro* (paramétrico: frecuencia,
  ganancia, Q y tipo de filtro por banda, presets propios).
- **ReplayGain** por canción o por álbum, leído de Vorbis/FLAC, ID3 y etiquetas de iTunes. Con margen automático.
- **Limitador suave**: no toca nada por debajo de −1 dBFS y nunca pasa de 0 dBFS.
- **Gapless** o **fundido cruzado** entre canciones (1–12 s): la siguiente entra mientras la anterior se apaga.
  Saltar silencios y velocidad 0,5×–2× sin cambiar el tono.
- **Mezclar la cola como un DJ**: tempo y tonalidad (rueda Camelot) calculados en el móvil, y la cola ordenada para
  que cada canción encaje con la siguiente. Opción de quitar el silencio del final de las canciones. Las canciones
  nuevas se analizan al añadirlas y el resto con el móvil cargando; lo analizado se guarda y no se repite.
- **Mezcla de las listas y editor de mezcla**: «Reproducir mezclada» recuerda el orden de mezcla de cada lista (aparte
  del suyo), también en los mixes automáticos. En el editor se cambia ese orden arrastrando, y cada transición se
  ajusta en un editor como el de Spotify: ondas por bandas que se arrastran, duración en compases, estilos y curvas de
  volumen, EQ de graves y filtro (paso bajo o alto) editables con puntos, con preescucha.
- **Descubrir canciones** para una lista, con tarjetas que se deslizan: a la derecha se añade, a la izquierda se
  descarta y arriba se salta. Suena el estribillo de cada una, con su portada nítida sobre la misma difuminada, y lo
  que sale después se parece a lo que vas añadiendo (artista, género, época, tempo y tonalidad).
- **Compartir con la tele** (en preparación): el móvil sirve su biblioteca en la red de casa para una app de Google TV,
  con emparejamiento por código. Nada sale a Internet.
- **Mono, balance y preamplificación.**
- **Temporizador** con apagado suave en el último medio minuto.
- **Salida USB bit-perfect** hacia un DAC externo (Android 14+, experimental).
- Aleatorio *inteligente* que evita poner seguidas canciones del mismo artista.

<br clear="right">

### Letras

- Letras sincronizadas desde `.lrc` junto al archivo o desde las etiquetas.
- Búsqueda en línea en [LRCLIB](https://lrclib.net), [NetEase Cloud Music](https://music.163.com) y [lyrics.ovh](https://lyrics.ovh), quedándose con la primera sincronizada.
  Solo se envían artista y título, y solo la primera vez que suena cada canción. Se puede apagar en Ajustes → Letras.
- Tamaño del texto ajustable; la línea actual se sigue sola.

### Para ti, sin algoritmos de terceros

<img src="docs/capturas/estadisticas.png" width="30%" align="right" alt="Estadísticas de escucha">

- **Seguir escuchando**, **mixes del día** por artista y género, y listas automáticas (*Tu mañana*, *Tu noche*,
  más escuchadas, olvidadas…). Todo se calcula en el móvil.
- **Estadísticas** por semana, mes, año o todo: tiempo total, canciones y artistas top.
- **Resumen en imagen** tipo *historia* (1080×1920) con tus minutos, el podio de artistas y tu canción del periodo, dibujado en el propio móvil.
- **Tu año en música** (y el resumen del mes pasado) en formato historias: minutos, un test, canciones y artistas top,
  la carrera entre artistas mes a mes, géneros, época, momentos del día, días, descubrimientos, calidad de audio y tu
  personalidad musical, con fragmentos de las canciones de fondo.

<br clear="right">

### Integración con el sistema

- **Widgets** de pantalla de inicio: uno de una fila (con barra de progreso táctil) y uno grande con aleatorio, repetir
  y saltos de ±10 s.
- **Mini controlador flotante** sobre Waze, Google Maps, OsmAnd, Organic Maps… que aparece solo mientras usas esas apps.
- Notificación multimedia, pantalla de bloqueo, auriculares y mandos Bluetooth a través de `MediaSession`.
- Tema claro, oscuro, AMOLED o del sistema, **color dinámico** (Material You) o **acento según la portada** que suena.
- Tamaño de interfaz y tamaño de letra ajustables.

### Gestos y animaciones

<img src="docs/capturas/atras-predictivo-derecha.png" width="30%" align="right" alt="Gesto de atrás predictivo a medias: la pantalla encoge y deja ver la anterior">

- **Atrás predictivo**: al deslizar desde un lateral, la pantalla encoge y sigue al dedo, y puedes arrepentirte antes
  de soltar.
- **Desliza entre pestañas** (Inicio, Canciones, Biblioteca, Ajustes) en vez de tocar la barra.
- El reproductor y el mini reproductor **siguen al dedo** al cerrarlos, abrirlos o cambiar de canción.
- El botón de reproducir **se transforma** en pausa en lugar de cambiar de icono.
- **Vibración** suave al pasar el punto de un gesto, al reordenar la cola y al recorrer el índice alfabético.
- Cada animación se puede apagar por separado, o todas a la vez, y su velocidad va del 50 % al 200 %. La vibración
  también se puede apagar.

Más detalles en [docs/ANIMACIONES.md](docs/ANIMACIONES.md).

<br clear="right">

### Tus datos, a salvo

- **Copia de seguridad** en un único JSON: listas (con su mezcla y lo descartado en «Descubrir»), transiciones,
  favoritas, etiquetas corregidas, canciones ocultas, estadísticas y letras. Al restaurar **fusiona** (nunca borra ni duplica) y reencuentra las canciones aunque cambies de móvil.
- Importa y exporta listas `.m3u`.

## Capturas

| Álbum | Tema claro con acento de la portada | Sonido | Ajustes |
|:---:|:---:|:---:|:---:|
| <img src="docs/capturas/album.png" width="200" alt="Ficha de un álbum"> | <img src="docs/capturas/claro-inicio.png" width="200" alt="Inicio con tema claro y acento según la portada"> | <img src="docs/capturas/sonido.png" width="200" alt="Ajustes de sonido"> | <img src="docs/capturas/ajustes.png" width="200" alt="Menú de ajustes"> |

### En horizontal

La interfaz se adapta: barra de navegación lateral y el reproductor a dos columnas, con la letra junto a los controles.

| | |
|:---:|:---:|
| <img src="docs/capturas/horizontal-reproductor.png" alt="Reproductor en horizontal"> | <img src="docs/capturas/horizontal-letra.png" alt="Letra sincronizada en horizontal"> |
| <img src="docs/capturas/horizontal-biblioteca.png" alt="Biblioteca en horizontal"> | <img src="docs/capturas/horizontal-inicio.png" alt="Inicio en horizontal"> |

<sub>Las capturas usan una biblioteca de demostración: música sintetizada, artistas, portadas y letras inventados.</sub>

## Descargar

> [!NOTE]
> Ignis Música está en **beta pública**. Es estable en el día a día, pero se ha probado en pocos dispositivos.
> Si algo falla, [abre una incidencia](https://github.com/jrc191/ignis-music-android/issues/new/choose).

1. Ve a [**Releases**](https://github.com/jrc191/ignis-music-android/releases) y descarga el APK de tu procesador:
   `arm64` para casi cualquier móvil desde 2017 (si dudas, este), `armv7` para móviles antiguos de 32 bits,
   `x86_64` o `x86` para emuladores, Chromebooks y tabletas Intel/AMD, o `universal`, que vale para todos pero pesa
   unas tres veces más.
2. (Opcional) Comprueba la huella: `certutil -hashfile IgnisMusica-….apk SHA256` debe coincidir con el `.sha256` publicado.
3. Ábrelo en el móvil y permite *instalar apps de origen desconocido* para tu navegador o gestor de archivos.
4. En la app, pulsa **Añadir carpeta** y elige dónde guardas tu música. El primer escaneo tarda según el tamaño de la biblioteca.

**Requisitos:** Android 8.0 (API 26) o superior, con procesador ARM (64 o 32 bits) o x86.

Guías de uso, preguntas frecuentes y qué APK elegir: en la [wiki](https://github.com/jrc191/ignis-music-android/wiki).

## Arquitectura

Tres módulos de Gradle, organizados por capas al estilo *Clean Architecture* y **MVVM**:

- **`nucleo`**: el dominio, en Kotlin puro (sin Android). Define modelos, interfaces y casos de uso, y tiene sus pruebas.
- **`motor`**: el reproductor y el procesado de audio, sin pantallas. La app le engancha lo suyo (widgets, mini
  controlador) con `MotorMusica.integraciones`.
- **`reproductor`**: la app del móvil (datos, interfaz, servicio, widgets y el servidor para la tele, paquete `compartir`).

El contrato de red entre el móvil y la tele (rutas y JSON, versión 1) está en `nucleo`, paquete `red`: lo comparten
las dos apps.

Así, el dominio y el motor se pueden reutilizar en una app para Google TV.

```mermaid
flowchart LR
    subgraph UI["presentation · Jetpack Compose"]
        A[MusicaActivity] --> VM[BibliotecaViewModel<br/>ReproductorViewModel]
        VM --> P[Pantallas · Ajustes · Ecualizador]
    end
    subgraph D["domain · Kotlin puro (módulo nucleo)"]
        UC[Casos de uso] --> R[(Interfaces<br/>Repositorios)]
        M[Modelos · Mixes · Duplicados · LRC]
    end
    subgraph DATA["data"]
        SQL[RepositorioSqlite] --> DB[(SQLite)]
        SAF[EscanerSaf + EtiquetasAudio]
        NET[LrcLib · NetEase · lyrics.ovh · fotos]
        BK[CopiaSeguridad]
    end
    subgraph PL["player · Media3 (módulo motor)"]
        MM[MotorMusica] --> EXO[ExoPlayer + FFmpeg]
        EXO --> PA[ProcesadorAudio<br/>EQ · ReplayGain · limitador]
    end
    SV[ServicioMusica<br/>MediaSession]
    VM --> UC
    VM --> MM
    SQL -.implementa.-> R
    SV --> MM
    W[widget] -.integraciones.-> MM
    O[overlay] -.integraciones.-> MM
```

| Paquete | Qué contiene |
|---|---|
| [`domain`](nucleo/src/main/java/dev/arranque/musica/domain) (módulo `nucleo`) | Modelos (`Cancion`, `Lista`…), casos de uso, generador de mixes, detector de duplicados, lector LRC, ajustes de audio, análisis de tempo y tonalidad, orden para mezclar, transiciones y recomendador de «Descubrir». |
| [`data`](reproductor/src/main/java/dev/arranque/musica/data) | SQLite, escáner SAF, lectura de etiquetas, letras en línea, fotos de artistas, copia de seguridad. |
| [`player`](motor/src/main/java/dev/arranque/musica/player) (módulo `motor`) | Motor sobre ExoPlayer con fundido cruzado, procesador de audio propio en la cadena (EQ biquad, ReplayGain, limitador). El servicio `MediaSession` queda en la app. |
| [`presentation`](reproductor/src/main/java/dev/arranque/musica/presentation) | Interfaz Compose, ViewModels, tema y paletas, animaciones y gestos, Recap, generación de imágenes para compartir. |
| [`widget`](reproductor/src/main/java/dev/arranque/musica/widget) / [`overlay`](reproductor/src/main/java/dev/arranque/musica/overlay) | Widgets de inicio y mini controlador flotante. |

**Decisiones de diseño**

- **Inyección de dependencias a mano** (`ContenedorMusica`): sin Hilt ni Koin, para mantener la app ligera y el grafo legible.
- **El audio se procesa dentro del reproductor**, no con el `Equalizer` del sistema: suena igual en todos los
  fabricantes y funciona también con los decodificadores FFmpeg.
- **SAF en lugar de `READ_MEDIA_AUDIO`**: la app solo ve las carpetas que le das, y así lee también `.lrc` y formatos que
  `MediaStore` no indexa.
- **Sin dependencias para etiquetas**: se leen con `MediaMetadataRetriever` y un lector propio de ReplayGain.

### Tecnologías

[Kotlin](https://kotlinlang.org) · [Jetpack Compose](https://developer.android.com/compose) + Material 3 ·
[AndroidX Media3](https://developer.android.com/media/media3) (ExoPlayer, MediaSession) ·
[NextLib](https://github.com/anilbeesetti/nextlib) (FFmpeg para Media3) · SQLite · Gradle Kotlin DSL

## Compilar

Necesitas [Android Studio](https://developer.android.com/studio) (trae el JDK 17+ y el SDK de Android).

```powershell
git clone https://github.com/jrc191/ignis-music-android.git
cd ignis-music-android
.\compilar.bat          # APK de depuración en IgnisMusica.apk
```

O ábrelo en Android Studio y ejecuta el módulo `reproductor`. En Linux/macOS: `./gradlew :reproductor:assembleDebug`.

Por defecto solo se empaquetan las librerías nativas de **arm64** (FFmpeg pesa mucho). Para un APK universal:
`./gradlew :reproductor:assembleDebug -PabiTodas`; para un APK por arquitectura más el universal, como en la
publicación: `-PporAbi`.

<details>
<summary><b>Publicar una versión firmada</b></summary>

1. Crea una clave de firma (una sola vez, y guárdala fuera del repositorio con copia de seguridad: si la pierdes,
   los usuarios tendrán que desinstalar para actualizar):

   ```powershell
   & "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore ignis-musica.jks -alias ignis-musica -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Crea `keystore.properties` en la raíz (está en `.gitignore`):

   ```properties
   storeFile=ignis-musica.jks
   storePassword=…
   keyAlias=ignis-musica
   keyPassword=…
   ```

3. Sube `versionCode` y `versionName` en [`reproductor/build.gradle.kts`](reproductor/build.gradle.kts) y ejecuta
   `.\publicar.bat`. Deja el APK y su SHA-256 en `dist\`.

Lo normal es publicar con un pull request de versión (`scripts/nueva-version.sh`): al fusionarlo, GitHub Actions
firma, etiqueta y crea la release. Los pasos y los secretos están en [CONTRIBUTING.md](CONTRIBUTING.md#publicar-una-versión).

</details>

## Privacidad

| Permiso | Para qué |
|---|---|
| `INTERNET` | Letras (LRCLIB, NetEase, lyrics.ovh) y fotos de artistas ([Deezer](https://developers.deezer.com/api)). Se envían solo el artista y el título. Las dos opciones vienen activadas y se apagan en Ajustes. |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Seguir sonando con la pantalla apagada. |
| `POST_NOTIFICATIONS` | La notificación con los controles. |
| `MODIFY_AUDIO_SETTINGS` | Pedir la salida USB bit-perfect (Android 14+). |
| `SYSTEM_ALERT_WINDOW`, `PACKAGE_USAGE_STATS` | Solo el mini controlador sobre apps de navegación; se conceden a mano en Ajustes del sistema y están apagados por defecto. |

No hay analíticas, ni registro de errores remoto, ni cuentas. La copia de seguridad la guardas tú donde quieras.
`allowBackup` está desactivado para que Android no suba la base de datos a la nube por su cuenta.

## Hoja de ruta

- [x] Biblioteca por carpetas, 23 formatos, duplicados, edición de etiquetas
- [x] Ecualizador paramétrico, ReplayGain, limitador, gapless/fundido, USB bit-perfect
- [x] Letras sincronizadas, mixes y estadísticas locales, widgets, copia de seguridad
- [x] Recap anual y mensual en formato historias
- [x] Gestos que siguen al dedo, atrás predictivo, animaciones activables una a una y vibración
- [x] Pruebas automatizadas del dominio (fundido, Camelot, orden y análisis) y CI con GitHub Actions
- [ ] Traducción al inglés
- [ ] Control remoto desde el reproductor de escritorio (en desarrollo)
- [ ] Publicación en F-Droid

Los cambios de cada versión están en el [CHANGELOG](CHANGELOG.md).

## Contribuir

Las incidencias y sugerencias son bienvenidas: usa las [plantillas](https://github.com/jrc191/ignis-music-android/issues/new/choose).
Para un cambio grande, abre antes una incidencia para comentarlo. El código, los comentarios y los mensajes de commit
están en español. Ramas, formato de los commits (`feat`, `fix`, `chore`…), CHANGELOG y publicación: [CONTRIBUTING.md](CONTRIBUTING.md).

## Licencia

[GPL-3.0](LICENSE) © José Ramos Contioso.
La app incluye [NextLib](https://github.com/anilbeesetti/nextlib) (GPL-3.0) y FFmpeg; Media3 y AndroidX son Apache-2.0.
Las fuentes [Inter](https://rsms.me/inter/) y [Manrope](https://github.com/sharanda/manrope) se distribuyen con la
licencia SIL Open Font License 1.1.
