<div align="center">

<img src="docs/icono.svg" width="112" alt="Icono de Ignis Tube">

# Ignis Tube

**Cliente de YouTube Music para Android con la interfaz de [Ignis Música](https://github.com/jrc191/ignis-music-android).**

[![Versión](https://img.shields.io/badge/versi%C3%B3n-0.1.0--dev-76F265)](https://github.com/jrc191/ignis-tube-android/releases)
[![Licencia: GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

</div>

> [!WARNING]
> **En desarrollo.** Hoy es Ignis Música con otro nombre: la parte de YouTube Music llega por fases
> ([plan](docs/PLAN.md)). Usar YouTube Music desde una app no oficial puede ir contra sus condiciones de uso.

## Qué es

Una app aparte de Ignis Música (`dev.arranque.tube`, se instala junto a ella) que suma el catálogo de YouTube Music
a la biblioteca local, sin cambiar la interfaz: buscar, reproducir, álbumes, artistas, listas, cuenta y descargas,
con el mismo reproductor, ecualizador, letras, widgets y animaciones. La idea es la de
[Metrolist](https://github.com/MetrolistGroup/Metrolist); la conexión con YouTube la hará
[InnerTubeX](https://github.com/MetrolistGroup/innertubex).

## Relación con Ignis Música

Este repo parte del historial de `ignis-music-android` y conserva su código y su paquete (`dev.arranque.musica`)
para poder traer sus mejoras:

```bash
git remote add ignis https://github.com/jrc191/ignis-music-android   # una vez por clon
git fetch --no-tags ignis && git merge ignis/main
```

`--no-tags`: las etiquetas de versión de Ignis Música no son de esta app. Lo propio de Ignis Tube va en archivos y
módulos nuevos, para que esos merges no choquen. Las funciones heredadas están descritas en el
[README de Ignis Música](https://github.com/jrc191/ignis-music-android#funciones).

## Compilar

Necesitas [Android Studio](https://developer.android.com/studio) (trae el JDK 17+ y el SDK de Android).

```powershell
git clone https://github.com/jrc191/ignis-tube-android.git
cd ignis-tube-android
.\compilar.bat          # APK de depuración en IgnisTube.apk
```

En Linux/macOS: `./gradlew :reproductor:assembleDebug`. Para un APK universal: `-PabiTodas`; uno por arquitectura
más el universal, como en la publicación: `-PporAbi`. Ramas, commits y publicación: [CONTRIBUTING.md](CONTRIBUTING.md).

## Licencia

[GPL-3.0](LICENSE) © José Ramos Contioso. Basado en Ignis Música (GPL-3.0). Incluye
[NextLib](https://github.com/anilbeesetti/nextlib) (GPL-3.0) y FFmpeg; Media3 y AndroidX son Apache-2.0. Las fuentes
[Inter](https://rsms.me/inter/) y [Manrope](https://github.com/sharanda/manrope) se distribuyen con la licencia SIL
Open Font License 1.1.
