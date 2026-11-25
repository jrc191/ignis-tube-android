# Ignis Música (Android)

Reproductor de música local para Android, parte de la suite [Ignis](https://github.com/jrc191/ignis).
Solo reproduce (sin descargas ni edición de etiquetas) y se puede controlar desde Ignis Desktop y al revés.

- **Motor:** Media3 / ExoPlayer con decodificadores FFmpeg (`nextlib`) para formatos que Android no abre (APE, WavPack, DSD, WMA…).
- **Interfaz:** Jetpack Compose (Material 3).
- **Requisitos:** Android 8.0+ (minSdk 26). Las librerías nativas se limitan a arm64 salvo que se pase `-PabiTodas`.

## Compilar

Con Android Studio instalado:

```powershell
.\compilar.bat
```

o desde Android Studio, abriendo esta carpeta y ejecutando el módulo `reproductor`.

## Repositorios relacionados

- [ignis](https://github.com/jrc191/ignis): visión, hoja de ruta y [plan del reproductor](https://github.com/jrc191/ignis/blob/main/docs/PLAN-REPRODUCTOR.md).
- [ignis-desktop](https://github.com/jrc191/ignis-desktop): escritorio de Ignis, con el reproductor de PC y el servidor del enlace.
