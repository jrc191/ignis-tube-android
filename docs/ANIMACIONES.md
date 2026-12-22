# Animaciones, gestos y vibración

Cómo se mueve Ignis Música y cómo añadir movimiento sin romper lo que ya hay. Todo está hecho con las APIs de
animación de Jetpack Compose: no hay Lottie, MotionLayout ni `AnimatedVectorDrawable`.

## Qué puede ajustar el usuario

En **Ajustes → Apariencia → Movimiento**:

- **Animaciones**: un interruptor general, una velocidad (50 %–200 %) y un interruptor por cada animación, agrupadas
  en *Reproductor*, *Navegación*, *Listas* y *Otras*. Apagadas, los cambios son instantáneos.
- **Vibración**: un toque suave al pasar el punto de un gesto, al reordenar la cola y al recorrer el índice
  alfabético. Además, Android respeta su propio ajuste de respuesta táctil.

## Gestos

### Atrás predictivo

Al deslizar desde un lateral, la pantalla sigue al dedo y se puede cancelar devolviendo el dedo al borde.

| Desde el borde izquierdo | Desde el borde derecho |
|:---:|:---:|
| <img src="capturas/atras-predictivo-izquierda.png" width="260" alt="Gesto de atrás desde el borde izquierdo: la pantalla encoge y se aparta un poco hacia la derecha"> | <img src="capturas/atras-predictivo-derecha.png" width="260" alt="Gesto de atrás desde el borde derecho: la pantalla encoge y se aparta un poco hacia la izquierda"> |

- **Mientras se arrastra**, la pantalla que se va encoge (hasta el 90 %), redondea las esquinas y se aparta como mucho
  32 dp hacia el lado del dedo, así que nunca va en contra de él. Por detrás asoma la anterior.
- **Al soltar**, sale siempre hacia la derecha, como con el botón atrás o la flecha ←: la pantalla anterior está
  «a la izquierda», porque las nuevas entran por la derecha.
- **El reproductor completo** baja y encoge con el dedo (el mismo efecto que arrastrarlo hacia abajo) y al soltar se
  cierra hacia abajo.
- Se apaga en *Animaciones → Gesto de atrás*; entonces atrás funciona sin seguir al dedo.

### Otros gestos

| Gesto | Qué hace | Vibra |
|---|---|---|
| Deslizar entre pestañas | Pasa de Inicio a Canciones, Biblioteca y Ajustes siguiendo al dedo. La marca de la barra inferior lo acompaña y se queda a medio camino entre dos pestañas; al tocar una lejana, recorre el trayecto con el carrusel (en horizontal, la barra lateral cambia al pasar la mitad: una marca que subiera y bajara iría en otra dirección que la pantalla). Desactivado mientras hay canciones seleccionadas. | — |
| Arrastrar el reproductor hacia abajo | Lo cierra; si no se llega al punto, vuelve con un muelle. | Al pasar el punto de cierre |
| Mini reproductor a los lados | Canción anterior o siguiente; la nueva entra desde el lado contrario. | Al pasar el punto de cambio |
| Mini reproductor hacia arriba | Abre el reproductor completo. | Al pasar el punto de apertura |
| Mantener pulsada el asa de una fila de la cola y arrastrar | Reordena la cola. | Al agarrar y en cada cambio de posición |
| Arrastrar por el índice alfabético | Salta a la letra, con una burbuja junto al dedo. | En cada letra nueva |

En las pestañas, las filas que se desplazan en horizontal (mixes, chips) se mueven primero; la pestaña cambia cuando
la fila llega a su final o si se desliza por otra zona. Los bordes de la pantalla siguen siendo el gesto de atrás.

## Reproducir y pausa

<img src="capturas/play-pausa.png" width="560" alt="Secuencia de la transformación de reproducir a pausa: el triángulo se parte en dos mitades que se enderezan hasta ser las dos barras">

El icono no se cambia por otro: se transforma. Las dos mitades del triángulo se enderezan hasta ser las dos barras de
la pausa (y al revés) en 220 ms. Está dibujado a mano en `IconoPlayPausa`, sobre la misma rejilla de 24 que los iconos
de Material, y las dos mitades se solapan un poco para que el suavizado no deje una raya entre ellas.

## Intro

En la tele sale una vez por arranque (no al volver con la app ya en marcha); en el móvil, solo la primera vez que se abre,
y acaba en la bienvenida. Está en [`intro/`](../reproductor/src/main/java/dev/arranque/musica/intro):

- `Intro.kt` decide si toca y pone la app debajo. La app se monta con el nombre quieto en pantalla: si eso para la imagen
  un momento, la intro espera en vez de dar un salto.
- `DibujoIntro.kt` dibuja cada instante sobre la rejilla de 24 del icono, sin desenfoques: el halo es un mapa de bits
  pequeño que se difumina una sola vez.
- `SonidoIntro.kt` toca los sonidos de `res/raw/intro_*`. Sus tiempos van a la par de `TiemposIntro`.

Se apaga en *Animaciones → Intro al abrir la app*. Con las animaciones apagadas (en la app o en Android), la tele entra
directamente y el móvil enseña la bienvenida quieta.

## Para quien toque el código

Las piezas están en [`presentation/Animaciones.kt`](../reproductor/src/main/java/dev/arranque/musica/presentation/Animaciones.kt)
y [`presentation/Vibracion.kt`](../reproductor/src/main/java/dev/arranque/musica/presentation/Vibracion.kt).

| Pieza | Para qué |
|---|---|
| `ms(base)` | Duración que respeta la velocidad elegida; con todo apagado devuelve 1 ms. Úsala en **todas** las duraciones y esperas. |
| `Animacion` | Catálogo de animaciones con interruptor. Su nombre se guarda en preferencias: no se renombra sin migrar. |
| `Animacion.spec(…)` / `specFinita(…)` | La animación indicada si está activa; si no, `snap()`. |
| `InfiniteTransition.bucle(…)` | Bucles infinitos. Con todo apagado no pide fotogramas y se queda quieto en `reposo`. |
| `resorte(…)` | Muelles que, con todo apagado, llegan al instante en vez de rebotar. |
| `Modifier.encogerAlPulsar(…)` | Encoge un pelo lo que se pulsa. |
| `ImagenQueAparece` | Portadas y fotos que llegan tarde aparecen con un fundido corto; las que ya estaban en memoria, al instante. |
| `HapticFeedback.vibrar(…)` | Toda vibración pasa por aquí, para que obedezca el ajuste. |
| `Umbral` | Vibra una vez al cruzar el punto de un gesto y se rearma si el dedo vuelve atrás. |
| `MarcaPestanas` (en `Pantallas.kt`) | Marca de la barra inferior de pestañas que sigue al carrusel; se dibuja detrás de los iconos en la fase de dibujo. |

**Criterios**

- Duraciones cortas (120–240 ms) y siempre con `ms(…)`.
- Mejor transformar en la fase de dibujo (`graphicsLayer`: escala, alfa, traslación) que cambiar el layout en cada
  fotograma.
- Nada de animar la entrada de cada fila al desplazar listas largas: en bibliotecas grandes se nota lento.
- Una animación nueva y opcional se añade a `Animacion` para que tenga su interruptor.
- Comprobación rápida de que una pantalla queda quieta con todo apagado: `adb shell dumpsys gfxinfo dev.arranque.musica reset`,
  esperar unos segundos sin tocar la pantalla y mirar `Total frames rendered` (en la tarjeta del test del Recap
  pasa de 371 fotogramas en 6 s a 0).
