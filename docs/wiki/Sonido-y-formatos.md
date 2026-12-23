# Sonido y formatos

## Formatos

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

**ALAC funciona**, tanto a 16 como a 24 bits, en archivos `.m4a`. La biblioteca lo distingue del AAC, que usa la misma
extensión, y sale en el filtro «Sin pérdida». En `.caf` no se abre.

### Por qué algunos se listan y no suenan

Para que suene un archivo hacen falta dos piezas: una que abra el contenedor y otra que descodifique el audio. Media3 no abre
APE, WavPack, DSD, TTA, TAK, WMA ni Musepack. Para casi todos falta también el descodificador en la compilación de FFmpeg
que lleva la app.

### Alta resolución

Con **Ajustes → Sonido → Alta resolución**, encendida de serie, los archivos de 24 bits pasan por el ecualizador y salen de la app
sin bajarlos a 16. El reproductor lo indica junto al formato, por ejemplo «FLAC · 24 bits · 96 kHz».

Lo que llegue al oído depende del resto: muchos móviles mezclan todo a 48 kHz, y el Bluetooth comprime. «Saltar silencios» trabaja
a 16 bits mientras está activado, y el modo USB bit-perfect tiene su propio camino. YouTube Music no ofrece audio sin pérdida.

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
- **Sin pisar las voces**: si las dos canciones tienen letra sincronizada, el fundido y la mezcla automática se mueven o se
  acortan para que no canten a la vez, salvo versos que rimen en canciones que encajan. Sin esa letra, funcionan como siempre.
- **Igualar el tempo**: las dos canciones van al mismo compás mientras se mezclan, hasta un 8 % de diferencia.
- **Quitar el silencio del final** y **saltar silencios**.
- **ReplayGain** por canción o por álbum, si el archivo trae la etiqueta.

## DAC por USB

En Android 14 o posterior hay un modo **USB bit-perfect**, experimental. Con ecualizador, balance, mono o normalización deja de
serlo; cuando está activo se lee «BIT-PERFECT» junto al formato.
