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
