# Desarrollo

Kotlin, Jetpack Compose y Media3. Compilar está explicado en el
[README](https://github.com/jrc191/ignis-tube-android#compilar), y las ramas, los commits y la publicación, en
[CONTRIBUTING](https://github.com/jrc191/ignis-tube-android/blob/main/CONTRIBUTING.md).

## Módulos

| Módulo | Qué lleva | Depende de |
|---|---|---|
| `nucleo` | Modelos, casos de uso e interfaces, en Kotlin puro | — |
| `motor` | ExoPlayer, ecualizador, fundidos y mezcla | `nucleo` |
| `enlinea` | YouTube Music con InnerTubeX | `nucleo` |
| `reproductor` | App del móvil: pantallas, datos, widgets y compartir | Todos |
| `tele` | App de Google TV: compila el código de `reproductor` con su manifiesto | Todos |
| `escritorio` | App de Windows: Compose para escritorio y libmpv | `nucleo`, y el código de `enlinea` |

## La app de Windows

`escritorio` es Kotlin para la JVM. Compila tal cual el código de `enlinea` y unos pocos archivos del móvil que no usan Android (la
tarea `compartido` de su `build.gradle.kts` dice cuáles), así que un arreglo de YouTube o del contrato de red vale para todas. El
sonido y el vídeo los pone libmpv, por JNA: por la JVM no pasa ninguna muestra de audio.

| Paquete | Qué lleva |
|---|---|
| `motor` | `MotorEscritorio` (el `ReproductorControl` de Windows), libmpv, cola, filtros, caché de audio y videoclip |
| `red` | Encontrar el móvil (mDNS), sincronizar con él y las fuentes de audio |
| `datos` | SQLite, escáner de carpetas, letras y ajustes |
| `ui` | Pantallas. Las diferencias entre estilos salen de `Paleta` y `Formas` |

`Mando` es lo que usan las pantallas para reproducir: manda en este PC o en el aparato en el que se escucha. El servidor es
el móvil y, si falta, la tele (`ServidorRelevo`), con las mismas rutas; `nucleo/red` tiene el contrato (`Mando.kt`: órdenes y estado de cada aparato; `Sesion.kt`: la sesión, quién suena y cómo pasa la música; `CentroSesion.kt`: lo que hace quien la lleva; `ReproductorConectado.kt`: el reproductor
de las pantallas, que enseña y maneja el del aparato en el que se escucha).

Para abrirla: `compilar-windows.bat` (con `instalador`, crea el `.msi`). En Linux: `./gradlew :escritorio:run`, con el paquete
`libmpv2`. La versión de libmpv está fijada en `scripts/libmpv.sh`.

## Reglas que conviene saber

- Una canción de YouTube Music es una `Cancion` con uri `yt://<id>`. El enlace del audio se pide justo al reproducir, porque
  caduca.
- Lo que cambie en un estilo tiene que funcionar en los tres, en vertical y en horizontal.
- Un ajuste nuevo va también en `IndiceAjustes.kt`; si no, el buscador de ajustes no lo encuentra.
- Todo el movimiento pasa por `Animacion`, para poder apagarlo. Detalle en
  [ANIMACIONES](https://github.com/jrc191/ignis-tube-android/blob/main/docs/ANIMACIONES.md).

## Relación con Ignis Música

El repo parte del historial de [Ignis Música](https://github.com/jrc191/ignis-music-android) y conserva su paquete
(`dev.arranque.musica`) para poder traer sus mejoras:

```bash
git remote add ignis https://github.com/jrc191/ignis-music-android   # una vez por clon
git fetch --no-tags ignis && git merge ignis/main
```

`--no-tags`, porque las etiquetas de versión de Ignis Música no son de esta app. Lo propio de Ignis Tube va en archivos y módulos
nuevos, para que esas fusiones no choquen.

## Esta wiki

Se edita en [`docs/wiki`](https://github.com/jrc191/ignis-tube-android/tree/main/docs/wiki) y se publica sola al entrar en `main`.
Lo que se cambie a mano en la web se pierde en la siguiente publicación.
