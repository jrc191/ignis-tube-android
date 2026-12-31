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
| `escritorio` | App de Windows y Linux: compila el código de `reproductor` con Compose para escritorio y libmpv | `nucleo`, y el código de `reproductor` y `enlinea` |

## La app de Windows y Linux

`escritorio` es Kotlin para la JVM y compila **las mismas pantallas que el móvil**: la tarea `compartido` de su `build.gradle.kts`
copia el código de `reproductor` y `enlinea`, menos los archivos que ahí se excluyen. Un cambio en una pantalla sale en las dos apps.
El sonido y el vídeo los pone libmpv, por JNA: por la JVM no pasa ninguna muestra de audio.

| Carpeta | Qué lleva |
|---|---|
| `src/android` | Lo justo de Android que usa el código compartido (`Context`, `SharedPreferences`, SQLite, `Bitmap`…), sobre la JVM |
| `src/main/…/musica/{player,data,compartir…}` | Lo que en el PC es distinto: mismo paquete y mismo nombre que el archivo excluido del móvil |
| `src/main/…/escritorio/motor` | `MotorEscritorio` (el `ReproductorControl` del PC), libmpv, cola, filtros y caché de audio |
| `src/main/…/escritorio/linux` | Lo que en Linux se pide al escritorio por D-Bus (MPRIS, notificaciones, portales) y sus carpetas |
| `src/main/…/escritorio/red` | Encontrar el móvil (mDNS), la sesión con él y las fuentes de audio |

En el código compartido, `Tele.enPc` distingue el PC. Si una pantalla usa algo de Android que falta, se añade a `src/android`.

La sesión la lleva el móvil y, si falta, la tele (`ServidorRelevo`), con las mismas rutas. El contrato está en `nucleo/red`:
`Mando.kt` (órdenes y estado de cada aparato), `Sesion.kt` (quién suena y cómo pasa la música), `CentroSesion.kt` (lo que hace quien
la lleva), `ReproductorConectado.kt` (el reproductor de las pantallas, que maneja el del aparato en el que se escucha) y
`DiarioListas.kt` (las listas con la hora de cada cambio, para juntarlas sin perder nada). `Copias.kt` es la copia de los archivos
entre el móvil y el PC, que lleva el PC (`CopiaBiblioteca`).

Para abrirla: `compilar-windows.bat` (con `instalador`, crea el `.msi`). En Linux: `./gradlew :escritorio:run`, con el paquete
`libmpv2` o tras compilar la suya con `scripts/libmpv-linux.sh`. La versión de libmpv está fijada en `scripts/libmpv.sh` (Windows,
ya compilada) y `scripts/libmpv-linux.sh` (se compila: la de las distribuciones arrastra más de 200 MB).

`./gradlew :escritorio:paqueteLinux` crea el `.tar.gz`: la app con su Java, y `escritorio/linux/instalar.sh`, que la pone en el menú.
`scripts/probar-linux.sh` lo instala, lo actualiza y lo quita en un contenedor de Fedora, o en el propio Bazzite con `IMAGEN=…`.

## Reglas que conviene saber

- Una canción de YouTube Music es una `Cancion` con uri `yt://<id>`. El enlace del audio se pide justo al reproducir, porque
  caduca.
- Lo que cambie en un estilo tiene que funcionar en los tres, en vertical y en horizontal.
- Lo nuevo del móvil va también en el PC, en el mismo cambio. Lo compartido sale solo; el sonido y el vídeo se hacen en `escritorio`.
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
