<div align="center">

<img src="docs/icono.svg" width="112" alt="Icono de Ignis Tube">

# Ignis Tube

**YouTube Music y tu música local en una sola app, para el móvil, Google TV, Windows y Linux.**

![Versión](https://img.shields.io/badge/versi%C3%B3n-0.1.0--beta.1-76F265)
[![CI](https://github.com/jrc191/ignis-tube-android/actions/workflows/ci.yml/badge.svg)](https://github.com/jrc191/ignis-tube-android/actions/workflows/ci.yml)
[![Licencia: GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

[Instalar](#instalar) · [Funciones](#funciones) · [Google TV](#google-tv) · [Windows y Linux](#windows-y-linux) · [Formatos](#formatos-de-audio) · [Wiki](docs/wiki/Home.md) · [Cambios](CHANGELOG.md)

</div>

<p align="center">
  <img src="docs/capturas/reproductor-escena.webp" width="250" alt="Reproductor en el estilo Escena">
  <img src="docs/capturas/reproductor-material.webp" width="250" alt="Reproductor en el estilo Material">
  <img src="docs/capturas/reproductor-cristal.webp" width="250" alt="Reproductor en el estilo Cristal">
  <img src="docs/capturas/reproductor-prisma.webp" width="250" alt="Reproductor en el estilo Prisma">
</p>

<p align="center"><sub>El mismo reproductor en los cuatro estilos: Escena, Material, Cristal y Prisma.</sub></p>

> [!WARNING]
> **En desarrollo.** Todavía no hay inicio de sesión ni descargas ([plan](docs/PLAN.md)). Es una app no oficial, sin
> relación con YouTube ni Google, y usarla puede ir contra las condiciones de uso de YouTube Music.

## Funciones

### Cuatro estilos, las mismas funciones

Cada estilo tiene sus propias pantallas, ventanas y controles, no solo otros colores. Se cambia en Ajustes → Apariencia.

<p align="center">
  <img src="docs/capturas/inicio-escena.webp" width="250" alt="Inicio en Escena">
  <img src="docs/capturas/inicio-material.webp" width="250" alt="Inicio en Material">
  <img src="docs/capturas/inicio-cristal.webp" width="250" alt="Inicio en Cristal">
  <img src="docs/capturas/inicio-prisma.webp" width="250" alt="Inicio en Prisma">
</p>

### YouTube Music, sin cuenta

- **Explorar**: búsqueda con sugerencias, géneros y momentos, y páginas de artista y de disco.
- **Seguir artistas**, con aviso de sus novedades en modo fan.
- **Radios** de lo que escuchas y listas del momento en Inicio; radio automática al acabar la cola.
- **Listas mezcladas**: canciones de YouTube Music y archivos tuyos en la misma lista.
- **Ahorro de datos** y **Solo con Wi-Fi**.

<p align="center">
  <img src="docs/capturas/explorar-escena.webp" width="250" alt="Explorar, con los géneros">
  <img src="docs/capturas/busqueda-escena.webp" width="250" alt="Resultados de una búsqueda">
  <img src="docs/capturas/artista-escena.webp" width="250" alt="Página de un artista">
</p>

### El vídeo y la letra, a tu manera

- **Videoclip oficial** sin sonido detrás de los controles; si no hay, la portada.
- **Letra sincronizada** entera o solo el verso que suena. El botón de la letra pasa de una forma a otra y a no ver ninguna.
- **Colócala donde quieras**: mantenla pulsada y arrástrala. La alineación se elige en Ajustes.
- **Controles transparentes**, para que el vídeo se vea entero.
- **En horizontal**, el vídeo a un lado o de fondo; un toque esconde los controles.

<p align="center">
  <img src="docs/capturas/versos-cristal.webp" width="250" alt="Versos sobre el videoclip">
  <img src="docs/capturas/letra-escena.webp" width="250" alt="Letra entera sobre el vídeo">
  <img src="docs/capturas/transparente-cristal.webp" width="250" alt="Controles transparentes">
</p>

<p align="center">
  <img src="docs/capturas/horizontal-cristal.webp" width="400" alt="Cristal en horizontal con el vídeo de fondo">
  <img src="docs/capturas/horizontal-transparente-escena.webp" width="400" alt="Escena en horizontal con controles transparentes">
</p>

### Tu biblioteca y tu sonido

- **Ecualizador** sencillo o paramétrico de hasta 12 bandas, uno por cada salida si quieres, con refuerzo de graves,
  crossfeed y limitador.
- **Alta resolución**: FLAC, ALAC, WAV y AIFF de 24 bits sin recortarlos a 16.
- **ReplayGain**, reproducción sin cortes, fundido entre canciones y mezclas al mismo tempo.
- **Historial, estadísticas y tu año en música**, que no salen del móvil.
- **Compartir** una canción como tarjeta para historias, con su portada o 15 segundos de su videoclip.
- **Listas por reglas**, que se rellenan solas, e **importar las de Spotify**.
- **Buscar una canción por una frase de su letra**.
- Widgets, accesos en el icono, botón en los ajustes rápidos, mini controlador flotante, temporizador, marcadores, velocidad y bucle A-B, y copia de seguridad.

<p align="center">
  <img src="docs/capturas/biblioteca-material.webp" width="250" alt="Biblioteca">
  <img src="docs/capturas/ecualizador.webp" width="250" alt="Ecualizador">
  <img src="docs/capturas/estadisticas.webp" width="250" alt="Estadísticas de escucha">
</p>

## Google TV

**Ignis Tube TV** es otra app, pensada para el mando y con los mismos cuatro estilos. YouTube Music funciona sola; para oír la
biblioteca del móvil se empareja con un código de 6 cifras y la reproduce por tu Wi-Fi. El móvil también hace de mando.

<p align="center">
  <img src="docs/capturas/tele-inicio-escena.webp" width="400" alt="Inicio de la tele en Escena">
  <img src="docs/capturas/tele-reproductor-cristal.webp" width="400" alt="Reproductor de la tele en Cristal">
</p>

## Windows y Linux

La misma app para el PC: las mismas pantallas, estilos y ajustes, en una ventana de cualquier tamaño. Se empareja con el móvil por tu Wi-Fi y, desde entonces, el móvil, el PC y la tele
son **una sola sesión**: suena en uno y los demás lo enseñan y lo manejan, la música pasa de uno a otro por donde iba, y las listas y
favoritas son las mismas en todos.
Cómo se instala y se conecta: [Windows](docs/wiki/Windows.md) · [Linux](docs/wiki/Linux.md).

## Formatos de audio

| Formato | Archivos | Estado |
|---|---|---|
| FLAC | `.flac` | ✅ Suena |
| **ALAC** (Apple Lossless) | `.m4a`, `.mp4` | ✅ Suena |
| WAV | `.wav` | ✅ Suena |
| Opus, Vorbis | `.opus`, `.ogg`, `.oga`, `.webm`, `.mka` | ✅ Suena |
| MP3, AAC | `.mp3`, `.aac`, `.m4a` | ✅ Suena |
| AIFF | `.aiff`, `.aif`, `.aifc` | ✅ Suena (sin comprimir) |
| Monkey's Audio, WavPack, TTA, TAK | `.ape`, `.wv`, `.tta`, `.tak` | ❌ Se listan, no suenan |
| DSD | `.dsf`, `.dff` | ❌ Se lista, no suena |
| WMA, Musepack | `.wma`, `.mpc` | ❌ Se listan, no suenan |

Los archivos de 24 bits se procesan y salen sin bajarlos a 16, también con el ecualizador. YouTube Music no ofrece audio sin
pérdida. Más detalle en [Sonido y formatos](docs/wiki/Sonido-y-formatos.md).

## Instalar

Para Windows, el archivo `-windows.msi` ([guía](docs/wiki/Windows.md)). Para Linux, también Bazzite, una orden ([guía](docs/wiki/Linux.md)). En el móvil necesitas Android 8.0 o posterior. En [ignis-tube-versiones](https://github.com/jrc191/ignis-tube-versiones/releases), abre
la beta (`v0.1.0-beta.1`) y descarga el APK que termina en `-arm64` para casi cualquier móvil, o el de `IgnisTubeTV` para la tele.
Después, la app se actualiza desde Ajustes → Novedades. [Guía paso a paso](docs/wiki/Instalacion.md).

## Compilar

Necesitas [Android Studio](https://developer.android.com/studio) (trae el JDK 17+ y el SDK de Android).

```powershell
git clone https://github.com/jrc191/ignis-tube-android.git
cd ignis-tube-android
.\compilar.bat          # APK de depuración en IgnisTube.apk
```

En Linux y macOS: `./gradlew :reproductor:assembleDebug` (móvil) y `./gradlew :tele:assembleDebug` (tele). Con
`-PabiTodas` sale un APK universal; con `-PporAbi`, uno por arquitectura más el universal. La de Windows, con `compilar-windows.bat`; la de Linux, con
`bash scripts/libmpv-linux.sh --dependencias` una vez y `./gradlew :escritorio:paqueteLinux`.

| Módulo | Qué lleva |
|---|---|
| `nucleo` | Dominio en Kotlin puro, con sus pruebas |
| `motor` | Reproductor (Media3), ecualizador y mezcla |
| `enlinea` | YouTube Music |
| `reproductor` | App del móvil |
| `tele` | App de Google TV: el mismo código con su manifiesto |
| `escritorio` | App de Windows y Linux (Compose para escritorio y libmpv) |

Ramas, commits y publicación: [CONTRIBUTING.md](CONTRIBUTING.md). Estructura y relación con Ignis Música:
[Desarrollo](docs/wiki/Desarrollo.md).

## Licencia

[GPL-3.0](LICENSE) © José Ramos Contioso. Basado en
[Ignis Música](https://github.com/jrc191/ignis-music-android) (GPL-3.0). Usa
[InnerTubeX](https://github.com/MetrolistGroup/innertubex) y
[NextLib](https://github.com/anilbeesetti/nextlib) (GPL-3.0), FFmpeg, [mpv](https://mpv.io) (GPL-2.0 o posterior, en el PC), y Media3 y AndroidX (Apache-2.0). Las fuentes
[Inter](https://rsms.me/inter/) y [Manrope](https://github.com/sharanda/manrope) llevan la SIL Open Font License 1.1. Los iconos de
Prisma son de [Lucide](https://lucide.dev), con licencia ISC.

<sub>Las capturas salen del código de la app con artistas, canciones, portadas y vídeo inventados.</sub>
