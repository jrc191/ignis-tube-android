# Changelog

Todos los cambios relevantes de Ignis Música para Android.
El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[Versionado Semántico](https://semver.org/lang/es/).

## [Sin publicar]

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

[Sin publicar]: https://github.com/jrc191/ignis-music-android/compare/v0.1.0-beta.1...HEAD
[0.1.0-beta.1]: https://github.com/jrc191/ignis-music-android/releases/tag/v0.1.0-beta.1
