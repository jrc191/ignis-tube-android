# Sonido y formatos

## Formatos

| Formato | Archivos | Estado |
|---|---|---|
| FLAC | `.flac` | ✅ Suena |
| **ALAC** (Apple Lossless) | `.m4a`, `.mp4` | ✅ Suena |
| WAV | `.wav` | ✅ Suena |
| Opus, Vorbis | `.opus`, `.ogg`, `.oga`, `.webm`, `.mka` | ✅ Suena |
| MP3, AAC | `.mp3`, `.aac`, `.m4a` | ✅ Suena |
| AIFF | `.aiff`, `.aif`, `.aifc` | ❌ Se lista, no suena |
| Monkey's Audio, WavPack, TTA, TAK | `.ape`, `.wv`, `.tta`, `.tak` | ❌ Se listan, no suenan |
| DSD | `.dsf`, `.dff` | ❌ Se lista, no suena |
| WMA, Musepack | `.wma`, `.mpc` | ❌ Se listan, no suenan |

**ALAC funciona**, tanto a 16 como a 24 bits, en archivos `.m4a`. La biblioteca lo etiqueta como «M4A», igual que el AAC, y por
eso no sale todavía en el filtro «Sin pérdida». En `.caf` no se abre.

### Por qué algunos se listan y no suenan

Para que suene un archivo hacen falta dos piezas: una que abra el contenedor y otra que descodifique el audio. Media3 no abre
AIFF, APE, WavPack, DSD, TTA, TAK, WMA ni Musepack. Para casi todos falta también el descodificador en la compilación de FFmpeg
que lleva la app.

### Alta resolución

Los archivos de 24 bits y hasta 96 kHz se abren, pero el reproductor los pasa a **16 bits** antes del ecualizador y de la
salida. YouTube Music no ofrece audio sin pérdida.

## Ecualizador

<p align="center">
  <img src="https://raw.githubusercontent.com/jrc191/ignis-tube-android/main/docs/capturas/ecualizador.webp" width="240" alt="Ecualizador">
  <img src="https://raw.githubusercontent.com/jrc191/ignis-tube-android/main/docs/capturas/ajustes-sonido.webp" width="240" alt="Ajustes de sonido">
</p>

- **Sencillo**: graves, medios y agudos.
- **Pro**: gráfico o paramétrico, hasta 12 bandas con frecuencia, ganancia, Q y tipo de filtro.
- **Uno por cada salida**: altavoz, cable, Bluetooth y USB.
- Refuerzo de graves, espacio, crossfeed para auriculares, balance, mono y limitador.
- Presets de serie y los tuyos.

Funciona también con YouTube Music.

## Entre canciones

- **Sin cortes** de serie, o **fundido** de hasta 12 segundos.
- **Igualar el tempo**: las dos canciones van al mismo compás mientras se mezclan, hasta un 8 % de diferencia.
- **Quitar el silencio del final** y **saltar silencios**.
- **ReplayGain** por canción o por álbum, si el archivo trae la etiqueta.

## DAC por USB

En Android 14 o posterior hay un modo **USB bit-perfect**, experimental. Con ecualizador, balance, mono o normalización deja de
serlo; cuando está activo se lee «BIT-PERFECT» junto al formato.
