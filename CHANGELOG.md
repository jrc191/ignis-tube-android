# Changelog

Todos los cambios relevantes de Ignis Tube para Android, Google TV, Windows y Linux.
El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[Versionado Semántico](https://semver.org/lang/es/).

Ignis Tube parte de [Ignis Música 0.3.0-beta.1](https://github.com/jrc191/ignis-music-android/blob/main/CHANGELOG.md):
lo anterior está en su CHANGELOG.

## [Sin publicar]

### Añadido

- **Prisma, un estilo nuevo** (Ajustes → Apariencia), en el móvil, el PC y la tele: colores neutros con uno solo de acento, cuatro tamaños
  de letra, iconos de línea y cristal líquido, que dobla lo que pasa por detrás, solo en lo que flota. Inicio empieza con una sola
  propuesta en grande y deja las herramientas al final; lo que suena y las pestañas van juntos en una pieza; y en el reproductor la
  portada llega de borde a borde. Los géneros de Explorar conservan su color, más suave. En claro y en oscuro.
- **Ignis Tube para Windows**: la misma app que la del móvil, con las mismas pantallas, los tres estilos (también el cristal
  desenfocado) y los mismos ajustes: Explorar, Descubrir, listas y mezclas, editor de transiciones, letra, videoclip al compás,
  ecualizador, historial, tu año en música y copia de seguridad. Se adapta al tamaño de la ventana. Suena también APE, WavPack, DSD
  y WMA. Al cerrar la ventana sigue junto al reloj.
- **Ignis Tube para Linux**, también en Bazzite: la misma app que la de Windows. Se instala con una orden, sin contraseña ni tocar el
  sistema, y se actualiza sola. Las teclas multimedia, los auriculares y la tarjeta de lo que suena del escritorio la manejan, también
  cuando suena en el móvil o en la tele. Usa el tema, el color de acento, la escala, las notificaciones y el selector de archivos de
  KDE y GNOME.
- **Las mismas listas y favoritas en el móvil, el PC y la tele**: lo que se crea, se cambia o se borra en uno pasa a los demás al
  momento por la Wi-Fi de casa. Lo que se cambia sin conexión se junta al volver. Las canciones que solo están en un aparato no se
  pierden de la lista.
- **Las mismas canciones en el móvil y en el PC** (en el PC, Ajustes → Tu móvil): cada uno copia por la Wi-Fi los archivos que le
  faltan del otro, para oírlos aunque no esté. Las que ya están en los dos no se repiten, y si se corta sigue donde lo dejó.
- **La app de Windows se actualiza sola**: con «Actualizar» se descarga la versión nueva, se cierra unos segundos y vuelve a abrirse,
  sin instaladores. El tutorial del PC enseña el ratón y los atajos, no los gestos del móvil.
- **Una sola sesión en el móvil, el PC y la tele**, por la Wi-Fi de casa: suena en uno y los demás lo enseñan y lo manejan desde
  su reproductor de siempre (pausa, posición, canción, lista, cola y, en el PC y el móvil, volumen). También entre el PC y la tele.
  Al poner música en otro, el primero se calla.
- **También sin el móvil**: si se apaga, sale de casa o deja de compartir, la tele pasa a conectar los aparatos y el PC se va a ella
  solo. Cuando el móvil vuelve, recupera su sitio. Ni la música ni lo que se ve en pantalla se cortan, y no hay que emparejar la
  tele con el PC: los presenta el móvil.
- **Dónde suena**: el botón de salida del móvil, el del PC y un botón nuevo en el reproductor de la tele pasan la
  música de un aparato a otro por donde iba. Con la música en el PC, los botones de volumen del móvil cambian el de allí.
- **Conectar al abrir la app** (Ajustes → Tele y PC): si hay algún aparato emparejado, no hace falta activar «Compartir» cada vez.
  Se puede apagar.
- **Lo que ya has oído de YouTube Music suena sin conexión** y sin volver a gastar datos: cada canción que se oye entera se guarda,
  hasta 512 MB (256 en la tele, 1 GB en el PC), y al llenarse se van las que hace más que no suenan. Además, mientras suena una se baja entera, y
  después la siguiente, para que un túnel o el metro no corten la música. Se elige el espacio, se vacía o se apaga en Ajustes → YouTube
  Music → Sin conexión.
- **Mixes según tu ánimo**, en su propia fila de Inicio, en el móvil, el PC y la tele: con energía, de fiesta, de buen humor, para
  relajarte, para concentrarte, romántico y para días grises. Mezclan lo tuyo (por género y, si está analizado, tempo y
  tonalidad) con listas de YouTube Music que pegan con tus artistas. Se puede quitar en Ajustes → Apariencia → Inicio.
- **Resolución del videoclip, hasta 1080p** (Ajustes → YouTube Music): automática, 480p, 720p o 1080p. La automática pide 1080p con
  Wi-Fi si la pantalla lo aprovecha, se queda en 480p con datos móviles y baja un escalón si la red o el móvil no pueden.
- **Ver el videoclip entero en horizontal**: un botón junto al temporizador, en los tres estilos, cambia entre llenar la pantalla
  (recorta arriba y abajo) y verlo sin recortar, con los bordes fundidos con la portada desenfocada. Se recuerda.
- **Ampliar la tarjeta antes de compartir**: se toca y se ve a pantalla completa, con el vídeo en marcha. Se amplía pellizcando y
  con dos toques va al vídeo y vuelve. No cambia lo que se comparte.
- **Álbumes completos**: al abrir uno de tu biblioteca salen todas sus pistas, las tuyas y las que no tienes, que suenan desde YouTube
  Music. Sin conexión, o sin Wi-Fi con «Solo con Wi-Fi», las que no tienes se ven en gris. Se guardan al abrir el álbum con conexión.
- **La música sigue donde la dejaste aunque se cierre la app**: al abrirla están la cola, la canción y el punto por donde iba, en pausa,
  en el móvil, el PC y la tele. En el móvil, además, sigue al darle a reproducir en los auriculares, el coche, el reloj o el widget, sin
  abrirla. Se apaga en Ajustes → Sonido → «Seguir con la app cerrada».
- **Elegir la versión que suena**: si de una canción de YouTube Music suena un archivo tuyo que no es, o no encuentra el que tienes, se
  corrige en su menú ⋮: otro archivo, siempre la de YouTube o lo automático. Si está sonando, cambia al momento y sigue por donde iba.
  Va en la copia de seguridad y la tele y el PC lo reciben del móvil.
- **Recuperar la cola anterior**: si pones otra cosa o limpias la cola, se vuelve a la que tenías, por donde iba, con «Recuperar
  anterior» en la propia cola, en el móvil, el PC y la tele. Si la habías preparado a mano, o al limpiarla, sale además «Deshacer».
- **La letra en el vídeo que se comparte**: la tarjeta «Vídeo musical» lleva debajo los versos a su tiempo, y palabra a palabra si la letra
  los trae, aunque el videoclip tenga introducción o cortes. Se ve antes de enviar y se quita con «Letra». Dice también en qué segundo de
  la canción empieza, para poner ahí el sticker de música.
- **Buscar por una frase de la letra**: en el buscador de la biblioteca, escribe lo que recuerdes y salen las canciones que lo
  dicen, con el verso resaltado y un botón para oírlas desde ahí. Mira las letras guardadas, también de lo que has oído en YouTube
  Music, y los `.lrc` de tus carpetas; sin tildes ni signos y sin conexión. En el móvil y en el PC.
- **Listas por reglas** (Biblioteca → Listas → «Nueva por reglas»): se rellenan solas con lo que cumple tus condiciones, como
  «Rock desde 2010», «añadidas hace menos de 30 días» o «favoritas que hace un mes que no suenan». Se mira artista, género, álbum,
  título, carpeta, año, duración, cuándo se añadió, cuánto y cuándo la has oído, favoritas, sin pérdida y si es de YouTube Music.
  Pueden cumplirse todas o alguna, con su orden y su límite. Van en la copia de seguridad. En el móvil y en el PC.
- **Importar listas de Spotify** (Biblioteca → Listas → «Importar lista»): con el .csv que saca Exportify, o el de otras apps, se
  crea la lista aquí. De cada canción se pone tu archivo si lo tienes y, si no, la de YouTube Music, solo si es la misma; las que
  no se encuentran se eligen a mano. En el móvil y en el PC.
- **Accesos en el icono de la app**: al mantenerlo pulsado, «Seguir escuchando», «Tu mix», «Tus favoritas» y «Buscar». En Windows
  salen con el botón derecho en la barra de tareas, y también junto al reloj.
- **Botón en los ajustes rápidos** del móvil: pausa o sigue la música, también con la app cerrada, y dice qué suena.
- **Elegir qué lleva la tarjeta**: logo y nombre de la app, solo el logo o ninguno, y con o sin el texto «Vídeo musical». Se recuerda.
- **Letra sin fondo** (Ajustes → Letra, o el botón de la propia letra): los versos y la letra entera van directamente sobre el vídeo o
  la portada, sin caja y sin oscurecerlos, con una sombra para que se lean. En los tres estilos; en el PC viene puesta.
- **Controles en la notificación con la música en otro aparato**: si suena en el PC o en la tele, el móvil enseña qué suena y dónde en
  la notificación y en la pantalla de bloqueo, y desde ahí se pausa, se pasa de canción, se adelanta y se cambia su volumen.

### Cambiado

- **Los filtros de Biblioteca y los buscadores flotan sobre las listas**, que pasan por debajo y se desvanecen hasta el título en vez de
  cortarse; en Cristal y Prisma son de cristal. El número de discos y el filtro de formato van con la lista y se van al bajar, para
  ver más portadas. La cola también se funde arriba y abajo. En todos los estilos, en el móvil y el PC.
- «Compartir con la tele» pasa a llamarse **«Tele y PC»** en Ajustes.
- **Si ya tienes la canción, suena la tuya**: al poner algo de YouTube Music desde cualquier sitio (búsqueda, discos, mixes, listas,
  radio o cola), si está en tu biblioteca suena tu archivo, con más calidad y sin gastar datos. En las listas, esas canciones llevan
  una carpeta y el formato de tu copia. Los remixes y los directos cuentan como otra canción. Si tu archivo no se puede abrir, suena
  la de YouTube Music.
- **Los mixes se adaptan a lo que escuchas**: sale más y antes lo que más pones, con más peso para las últimas semanas, tus
  favoritas y los artistas que sigues; lo que sueles quitar a medias sale menos. Siguen igual todo el día y cambian al siguiente.
- **Mixes de tus artistas**: son los de quienes más escuchas, no los de más canciones en el móvil, y suman artistas parecidos.
- **También con música de YouTube**: los mixes, «Más escuchadas», «Tus favoritas», «Redescubre» y la lista de cada hora cuentan
  lo que suena de YouTube Music, así que salen aunque no tengas archivos. Con ahorro de datos no se pide nada nuevo para ellos.
- **El mini reproductor se estira hacia donde lo arrastras** y rebota al soltarlo, en los tres estilos. En Cristal, además, una luz
  suave sigue al dedo. Se quita con «Gestos que siguen al dedo», en las animaciones.
- **La ventana de actualizar, rediseñada** con el aspecto de cada estilo: la versión que tienes y la nueva, cuánto se ha bajado y
  las novedades. La descarga ya se puede cancelar y, si cierras el instalador sin querer, se abre otra vez sin volver a bajarla.
- **Inicio en pantallas grandes** (el PC y las tabletas): lo que suena o tu mix, en grande, con tus mixes y accesos al lado; los atajos,
  juntos arriba, y las filas de portadas llenan el ancho. En el PC salen flechas al pasar el ratón por una fila.
- **Las portadas y las fotos salen antes**: las de YouTube Music se guardan (hasta 150 MB) y no se bajan otra vez cada vez que se abre la
  app, también sin conexión. Se bajan más a la vez, y Explorar recuerda los géneros con su foto.
- **La app de Windows se abre en la mitad de tiempo**, y gasta menos procesador al hacerlo.
- **En el PC, la letra se mueve arrastrándola** sin más, sin mantenerla pulsada, y es más grande en ventanas grandes.
- **El vídeo que se comparte empieza justo donde va la canción**: si suena por 1:36, empieza en 1:36, aunque el videoclip lleve
  introducción o cortes. Se ve de cerca dónde empieza y dónde acaba, y con los tiradores se recorta o se alarga, de 3 a 30 segundos.
  En el móvil y en el PC. El enlace del vídeo también se abre por ahí.

### Corregido

- **El buscador de Explorar ocupa menos y ya no va pegado a lo de debajo**: la barra es más baja y los géneros y resultados empiezan
  un poco más abajo, en los cuatro estilos y también en el PC.
- En la cola, el ecualizador y las estadísticas, las filas de botones que se deslizan ya no se cortan antes de llegar al borde.
- En Cristal, al cambiar entre claro y oscuro las pestañas ya no se quedan con el color del tema anterior.
- En Cristal, el difuminado de la cabecera ya no tapa los filtros de Biblioteca ni los del buscador.
- **La app ya no puede cerrarse al recuperar la cola en pausa**, ni al pedir sin conexión una canción que no llega a sonar: el
  servicio de música solo se arranca al ir a sonar, y si al final no suena, se quita solo.
- **Las colas guardadas ya no pierden las canciones de YouTube Music** al cambiar de una a otra. Tampoco se vacía la que tenías al
  empezar una cola nueva con la app recién abierta.
- **La última palabra ya no se repite al mezclar dos canciones**: para la mezcla, un segundo reproductor retoma el final de la que se
  va, y entraba hasta medio segundo tarde, sobre todo por Bluetooth. Ahora se pone a la par en silencio unos segundos antes,
  comparando lo que suena en cada uno. Además, el volumen de la mezcla cambia de forma continua y no a saltos.
  En Ajustes → Transiciones se ve cómo fue la última, por si alguna no suena.
- **Canciones de YouTube Music que se quedaban en 0:00**: YouTube rechaza muchas peticiones según cómo le llegan, sobre todo recién
  abierta la app. Ahora el audio y los videoclips van por una conexión propia que sí acepta, y si la rechaza prueban con otra; si
  aun así una no suena, se avisa y se pasa a la siguiente.
- **«Reproduciendo desde…» va centrado de verdad**, en los tres estilos, en vertical y en horizontal, tenga los botones que
  tenga cada lado. En Material y Cristal, y en Escena en horizontal, el temporizador pasa a la izquierda para dejarle sitio.
- **Videoclips que se cortaban al minuto** y dejaban la portada: YouTube los limita a algunas sesiones anónimas. Ahora se cambia de
  sesión y el vídeo sigue por donde iba.
- **Videoclips que no salían porque la canción «dura demasiado»**, aunque fuera corta: pasaba con las que YouTube da sin duración,
  como las populares de la página de un artista. Ahora se mira cuánto dura su audio.
- **Títulos que se cortaban contra un bloque invisible**: al cambiar de canción deslizando, en el mini reproductor pasan por detrás
  de los botones; en el reproductor, los títulos largos se desvanecen en los extremos en vez de cortarse en seco.
- En Cristal, la franja difuminada de arriba ya no emborrona el filtro de Inicio, el buscador de Explorar ni el título de un disco: solo
  sale cuando hay algo pasando por debajo.
- En Windows, con la ventana maximizada ya no queda una línea blanca junto a la barra de tareas.
- Al soltar la letra entera después de moverla, a veces se quedaba descolocada y con el fondo de estar agarrada.
- Las canciones que están en el móvil y en el PC salen una sola vez aunque cambien el disco, las etiquetas o el nombre del archivo, o
  aunque se muevan de carpeta en uno de los dos. Si ya se había copiado una que tenías, se quita la copia. Tampoco se repiten en las
  listas, y el corazón es el mismo en los dos.

## [0.1.0-beta.1] - 2026-12-23

### Añadido

- **Tutorial** la primera vez que se abre la app, después de la bienvenida: buscar, el mini reproductor, los gestos del
  reproductor, la letra, Descubrir y el sonido, cada uno con su animación. Se puede saltar y volver a ver en Ajustes → Ayuda.
- **Videoclip en el reproductor también en Material y Cristal**. En Cristal llena la pantalla y los controles flotan en un
  panel de vidrio; en Material va en el sitio de la portada. En horizontal va a un lado o de fondo, como en Escena: se
  cambia con el botón que lleva el propio vídeo. Con la letra abierta se queda atenuado detrás. Se elige cuándo en
  Ajustes → YouTube Music.
- **En Escena, la letra también sobre el vídeo**, con los botones a la vista, además de en su hoja; en vertical y en
  horizontal. Se abre con el botón de la letra y se cambia de una a otra desde ella misma o en Ajustes → Letra.
- **Versos en el reproductor (experimental)**: el verso que suena, con los de al lado, sobre el videoclip o la portada, y
  cada estilo a su manera. Solo con letra sincronizada. Se activa en Ajustes → Letra. El botón de la letra pasa de los
  versos a la letra entera y a no ver ninguna.
- **En horizontal, un toque esconde los controles** y la cabecera, y otro los devuelve, en los tres estilos: quedan solo el
  vídeo y la letra.
- **Mezclas y fundidos sin pisar las voces**: con la letra sincronizada de las dos canciones, el cambio espera a que acabe de
  cantar la que se va o se acorta para que quepa en la introducción de la otra. Si las dos cantan justo en el cambio, una acaba y
  entra la siguiente. Solo cantan a la vez los versos que riman, y si además encajan en tono y tempo. Las transiciones elegidas a
  mano no se tocan.
- **Resumen del año y del mes, rediseñados**: láminas a todo color con cifras y portadas que llenan la pantalla, el disco al que
  más has vuelto, un reloj con tus horas y un calendario con cada día de música. Solo salen las que tienen datos, también con
  música de YouTube, y sus fragmentos ya suenan. Desde Estadísticas se abre además el mes en curso.
- **El videoclip va al compás de la canción** aunque lleve introducción, diálogos en medio o partes quitadas: se compara su
  audio con el de la canción y se salta a la escena que toca. Se calcula por adelantado, para la canción que suena y las dos
  siguientes de la cola, y se recuerda. Mientras no está en su sitio se ve la portada.
- **Solo si va al compás** (Ajustes → YouTube Music): un vídeo que lleva otra versión de la canción ya no se pone. Se puede
  desactivar. Al lado, **Ajuste fino del vídeo** lo adelanta o lo retrasa hasta un segundo, por si los auriculares tardan en sonar.
- **Elegir qué parte del vídeo se comparte**: en «Vídeo musical», una barra con los 15 segundos que saldrán, que se arrastra por
  todo el vídeo o se afina de segundo en segundo, y se ve al momento dentro de la tarjeta.
- **Controles transparentes** (Ajustes → Apariencia): en vertical y en horizontal, los botones del reproductor y los versos van
  sin panel, sin fondo y sin oscurecer la imagen. En Material, además, el videoclip llena la pantalla también en vertical.
  Viene desactivado.
- **La letra se pone donde quieras**: se mantiene pulsada y se arrastra, tanto los versos del reproductor como la letra
  entera. Se recuerda un sitio en vertical y otro en horizontal, y se devuelve al suyo desde el menú ⋮.
- **Alineación de la letra** (Ajustes → Letra): izquierda, centrada, derecha o justificada.
- **Las mismas funciones en los tres estilos** del móvil. Material y Cristal ganan el botón de **compartir en foto o en vídeo** en
  el reproductor; las tarjetas al deslizar hacia arriba (letra, artista, conciertos, créditos y lo siguiente); de dónde sale lo
  que suena; el temporizador a la vista; la letra en una hoja aparte, y tocar la imagen para esconder la cabecera. Escena gana
  **repetir**, el formato del audio, los marcadores en la barra, el vídeo a un lado en horizontal, los datos del disco en su
  página y cerrar el reproductor deslizándolo hacia abajo. La hoja de la salida de audio, con lo que suena ahora y el volumen,
  es igual en todos.
- **Alta resolución**: los archivos de 24 bits se procesan y salen sin bajarlos a 16, también con el ecualizador, la velocidad,
  las mezclas o la normalización. Después depende del móvil y de los auriculares. Se apaga en Ajustes → Sonido, y el
  reproductor indica los bits junto al formato.
- **AIFF** (y AIFF-C sin comprimir), con su duración, sus etiquetas y su portada: salían en la biblioteca, pero no sonaban.
- **ALAC con su nombre**: los `.m4a` sin pérdida dejan de salir como «M4A» y entran en el filtro «Sin pérdida». Los que ya
  tenías se releen solos en la siguiente sincronización.
- **Buscador en los ajustes** del móvil, por título o descripción: al tocar un resultado se abre su pantalla y se ilumina.
- **La letra se quita deslizándola hacia abajo**, en los tres estilos: sigue al dedo y, al soltar, se cierra o vuelve a su
  sitio. En Escena sube desde abajo como una hoja, con su asa. Vale desde la cabecera y desde los versos, cuando se está al
  principio de la letra.
- **Intro al abrir la app**: unos hilos de luz dibujan la nota del icono de una pasada, se enciende y sale el nombre, con su
  propio sonido. En la tele sale cada vez que arranca y acaba entrando en la app por la cabeza de la nota; mientras, la
  app se prepara detrás. En el móvil sale solo la primera vez que se abre y termina en una bienvenida para ir a Explorar o
  elegir la carpeta de tu música. Un toque o cualquier botón del mando la salta, y se apaga en Ajustes → Apariencia →
  Animaciones. En el móvil no suena si está en silencio.
- **Ignis Tube TV en los tres estilos**: Material y Cristal tienen ahora sus propias pantallas para el mando, no las del
  móvil estiradas. Inicio, búsqueda, biblioteca, ajustes, reproductor y la página de discos y listas cambian de aspecto con
  cada estilo y hacen lo mismo. Al abrir un disco o una lista, el mando cae en «Reproducir»; al volver, en la tarjeta en la
  que se estaba.
- **Buscar hablando en la tele**, si la tele tiene reconocimiento de voz: botón de micrófono en Explorar o la tecla de
  buscar del mando, cuando le llega a la app. La música se para mientras se habla.
- **Inicio nuevo**, con más cosas y cada estilo a su manera: saludo como título y filtros «Todo», «Tu música» y
  «Descubrir»; **accesos rápidos** a tus favoritas, listas, álbumes y artistas; lo escuchado recientemente; mixes;
  **novedades de los artistas que sigues**; radios; listas del momento; artistas para descubrir; lo añadido hace poco; y tu
  música en cifras, con tu año en música en diciembre y enero. Los cinco botones grandes de antes son ahora atajos
  pequeños. Escena lo enseña en rejilla y filas de portadas; Cristal, con tarjetas altas y botones redondos; Material, con lo
  que suena en grande, los mixes en carrusel y lo reciente en columnas. Mantener pulsada una canción abre su menú.
- **Elegir qué sale en Inicio**: Ajustes → Apariencia → Inicio, parte por parte. Vale también para la tele, que ahora
  enseña además tus listas y las novedades.
- **Compartir una canción como tarjeta para historias** (formato vertical), desde el reproductor o el menú de cualquier
  canción: su portada o la miniatura de su videoclip, con el fondo que elijas (portada difuminada, color, degradado o una
  foto tuya). Va a las historias de Instagram, WhatsApp, SMS u otra app, o se guarda en la galería. El enlace se copia
  para pegarlo en la historia.
- **Reproductor del móvil con el estilo Escena**, como el de las apps de música: el **videoclip de la canción** sin
  sonido detrás (o su portada), la portada pequeña con el título, ⊕ para favoritas y el botón blanco de
  reproducir. Al bajar salen la letra, el artista con «Seguir», sus conciertos, los créditos y lo que suena a
  continuación. El vídeo se elige en Ajustes → YouTube Music → «Vídeo en el reproductor» (nunca, solo con Wi-Fi o
  siempre) y no se pone nunca con «Ahorro de datos».
- **Álbumes y listas con el estilo Escena**: la portada grande sobre su color y, al bajar, se difumina mientras el
  título pasa a la barra de arriba; botón verde redondo para reproducir.
- **Estilo Escena**, el de las apps de música de la tele, y el de serie (Ajustes → Apariencia para volver a Material o
  Cristal): negro, verde intenso y títulos grandes y gruesos. En el móvil, la barra de pestañas sobre un degradado a
  negro, filtros en píldoras y el mini reproductor del color de la portada.
- **Ignis Tube TV con el aspecto de las apps de música de la tele** (estilo Escena): barra lateral de iconos con la
  píldora blanca del foco; Inicio con lo enfocado a lo grande y tarjetas con aro blanco; **reproductor a pantalla
  completa** con la portada fundida con el negro, botones redondos para el mando, ±10 s en la barra de progreso y los
  controles que se apartan solos; **buscar con un teclado en pantalla** y los resultados al lado según se escribe;
  **«Tu biblioteca»** con filtros Todo, Listas, Artistas y Álbumes; y Ajustes con un **perfil** y accesos grandes,
  entre ellos «Actualizaciones» para instalar la versión nueva desde la propia tele.
- **Géneros y momentos en Explorar**, como en Apple Music: sin nada buscado, debajo de tus artistas sale una rejilla de
  tarjetas con el color de cada género, una foto teñida de ese color y su nombre. Al tocar una, su página crece desde la
  tarjeta: el nombre en grande, un carrusel con lo destacado y filas de listas. La página ya se pidió al ver la
  tarjeta, así que se abre al momento. Con ahorro de datos, las tarjetas van solo con su color.
- Al tocar el buscador de Explorar salen las búsquedas recientes; el buscador flota sobre la lista, que pasa por debajo.
- Las tarjetas (géneros, listas, discos y radios) se hunden un poco al pulsarlas. Se puede apagar en Ajustes →
  Animaciones → «Tarjetas», junto con la entrada escalonada y el zoom de la página del género.
- **Ignis Tube TV no se queda parada con una canción que no suena**: si la del móvil no llega (móvil apagado, bloqueado o
  en otra red) o la tele no puede con su formato, suena la misma desde YouTube Music, con su título y su portada. Si
  tampoco está allí, se salta sola con un aviso en lugar de quedarse con «Archivo no encontrado»; tras cinco seguidas sin
  que suene nada, se para.
- **Actualizarse desde la app** (móvil y tele): Ajustes → Novedades → «Comprobar ahora» y, si hay versión nueva,
  «Descargar e instalar». Se descarga en la propia app y se abre el instalador de Android, sin pasar el APK a mano. La
  versión de prueba sigue las compilaciones de prueba; la tele, su propio APK.
- **El móvil controla la tele**: con la tele abierta y emparejada (y el móvil compartiendo), encima del mini reproductor
  sale «Reproducir en <tele>». Lo que suena pasa a la tele y desde el móvil se pone cualquier lista, se pausa, se pasa de
  canción o se busca; una barra enseña lo que suena allí. «Móvil» lo devuelve al móvil por donde iba.
- **Ignis Tube TV con aspecto de app de tele**: barra lateral de cristal que se despliega con el mando (con lo que suena y
  si va con tu móvil o sola), e Inicio con lo enfocado a lo grande sobre su imagen y filas de tarjetas: lo último que
  sonó, mixes, radios, artistas parecidos, listas actuales y álbumes.
- **Inicio con YouTube Music**: además de los mixes, radios de los artistas que más escuchas y de los que sigues, radios de
  artistas parecidos y las listas actuales de YouTube Music. Aparecen también si no tienes música en el móvil.
- **Guardar como lista** mixes, radios y listas de YouTube Music, con el nombre que quieras, para seguir añadiéndoles
  canciones. Las canciones de YouTube Music ya se pueden añadir a tus listas («Añadir a listas…»).
- **Listas sin conexión**: sin red (o sin Wi-Fi con «Solo con Wi-Fi»), las canciones de YouTube Music de tus listas salen
  atenuadas y el reproductor las salta; suena lo que tienes en el móvil y las demás vuelven al volver la conexión.
- **Búsqueda completa en Explorar**: primero lo que más coincide (un artista, un disco o una canción, con su botón para
  abrir o reproducir), luego filas de artistas y de álbumes y sencillos, y después las canciones.
- **Nueva página de artista**: su foto a lo ancho con su nombre y oyentes, botones de aleatorio, reproducir y seguir,
  su último lanzamiento, «Populares» en páginas de cinco (con una carpeta en las que ya tienes; suena tu archivo), lo que
  tienes de él, sus álbumes y sencillos con su tipo y pistas, y artistas parecidos. Compartir y más opciones arriba.
- **Página de disco**: al pulsar un álbum o sencillo de YouTube Music se ven sus canciones; «→» abre la discografía entera.
- **Seguir artistas** con la estrella de su página: como seguidor, lo suyo sale antes en las búsquedas y Explorar enseña
  tus artistas y sus novedades; en **modo fan**, además, una notificación cuando sacan un disco o una canción nueva.
  Los que sigues están en Ajustes → YouTube Music.
- **Ignis Tube para Google TV** (app aparte, «Ignis Tube TV»): la misma app que la del móvil, con su estética y sus
  funciones, en horizontal y para el mando. Se empareja con el móvil con un código (en «Tu móvil») y usa su biblioteca
  por la red de casa: canciones, listas, letras, portadas y las mezclas del editor. YouTube Music funciona igual que en
  el móvil.
- **Radio al acabar la cola**: cuando suena la última canción, se añaden otras parecidas a la última de YouTube Music
  de la cola. Se puede apagar en Ajustes → YouTube Music.
- **Portada en la notificación** (y en la pantalla de bloqueo) para las canciones de YouTube Music.
- **Sugerencias en Explorar** mientras escribes, como en YouTube Music. Pulsar una la busca; el lápiz la copia al campo
  para seguir escribiendo.
- **Inicio sin música en el móvil** ya no dice «biblioteca vacía»: lleva a Explorar y deja elegir la carpeta aparte.
- **Ajustes de YouTube Music** con dos interruptores, apagados de serie:
  - **Ahorro de datos**: audio de menor calidad, miniaturas más pequeñas y sin cargar por adelantado la siguiente
    canción de YouTube (el fundido sigue funcionando).
  - **Solo con Wi-Fi**: con datos móviles o un punto de acceso no se busca ni suena nada de YouTube Music. Explorar lo
    explica, la página de artista enseña solo tu biblioteca y las canciones de YouTube de la cola se saltan con un
    aviso. Si se pierde el Wi-Fi a mitad de una, suena lo ya descargado y se pausa con un aviso.
- **Página de artista con YouTube Music**: al abrir un artista (desde la biblioteca, el reproductor, el menú de una
  canción o Explorar) se ven en una sola página sus canciones de la biblioteca, sus populares en YouTube Music (sin las
  que ya tienes) y sus álbumes y singles. «Reproducir» y «Aleatorio» ponen todo en una sola cola. Si no tienes nada
  suyo, la página funciona igual con lo de YouTube; si YouTube no lo encuentra, ofrece buscarlo en Explorar.
- **Pestaña Explorar**: buscador de YouTube Music en la barra de pestañas, con las búsquedas recientes. Las canciones de
  YouTube tienen menú (a continuación, a la cola, en una cola nueva, buscar más del artista y compartir el enlace), y
  pulsar el artista en el reproductor lleva a Explorar con su nombre buscado.
- **Todo lo de Ignis Música 0.4.0-beta.1**: estilo cristal con barra de pestañas de vidrio, desenfoque en los bordes,
  hojas y diálogos de cristal, fondo animado, widget de tira, varias colas, marcadores, explorar por carpetas,
  ecualizador por salida, refuerzo de graves y espacializador, historial por días y avisos de versiones nuevas.
- Ignis Tube es una app aparte de Ignis Música: tiene su propio nombre y se instala junto a ella sin tocar sus datos.
- **Buscar en YouTube Music**: la búsqueda enseña también canciones de YouTube Music (al final de «Todo» y en la
  pestaña «YouTube»), sin cuenta. Al pulsar una suena con el reproductor de siempre (ecualizador, fundido, letras),
  seguida del resto de resultados. Sus portadas son las miniaturas de YouTube.

### Cambiado

- **Los controles de Cristal ocupan mucho menos**: todos los botones van en una fila. El volumen está al tocar la salida de
  audio.
- **En Escena, la cabecera del reproductor se esconde sola**, como en los otros estilos. Vuelve al deslizar hacia abajo o al
  tocar el vídeo.

### Corregido

- Cuando YouTube no manda el videoclip entero, Ajustes → YouTube Music dice hasta dónde ha llegado y qué se ve después según
  «Solo si va al compás» (antes decía siempre que se repetía). El motivo técnico va aparte.
- Las canciones con más de cuatro artistas los enseñan todos, no solo los cuatro primeros.
- «Mantener la pantalla encendida» funciona con el reproductor abierto en los tres estilos (portada, vídeo, versos y letra), y no
  deja de hacerlo al cambiar de canción.
- Los videoclips con franjas negras grabadas en la propia imagen llenan la pantalla sin ellas.
- **El historial enseña también lo escuchado en YouTube Music**, y las estadísticas ampliadas y el recap lo cuentan. Se
  guardaba, pero esas pantallas solo miraban la biblioteca del móvil: sale también lo que ya habías escuchado. Lo último que
  sonó va primero también dentro de la misma hora.
- **La letra del reproductor se puede quitar**: su botón pasa de los versos a la letra entera y a no ver ninguna.
- **Los botones del reproductor de Escena salen centrados en horizontal**: el hueco de la cámara los corría a un lado.
- **El aviso de versiones nuevas llega solo**: antes solo se miraba al arrancar la app desde cero y una vez al día. Ahora
  se mira cada vez que se vuelve a ella y, en el móvil, también en segundo plano, con una notificación.
- **Compartir el «Vídeo musical» manda un vídeo de verdad**: antes salía una imagen fija del videoclip. Ahora se montan 15
  segundos dentro de la tarjeta, se ven en la vista previa y se envían a Instagram, WhatsApp u otra app, o se guardan en
  la galería. Va sin sonido: en Instagram, la canción se añade con el sticker de música. Si no se puede preparar, se
  avisa y va la imagen.
- **En horizontal, cada estilo es el mismo que en vertical**: Escena tiene su barra lateral, su reproductor a pantalla
  completa con el videoclip y sus tarjetas en dos columnas, en lugar de los de Material. Los álbumes, listas y opciones
  aprovechan el ancho en los tres, y el título del reproductor ya no se corta entre los botones.
- **El videoclip del reproductor Escena ya se carga**: YouTube solo lo da con su protocolo de trozos (SABR), que la app no
  usaba. Se baja según se ve y, si YouTube lo corta a mitad, se repite lo que haya llegado.
- **Cada estilo tiene ya sus propias ventanas**, no solo su color: salida de audio, letra, temporizador, velocidad,
  marcadores, transición, cola y ecualizador del reproductor, y los menús, diálogos, avisos, botones y Ajustes de toda la
  app. En Escena no salen las opciones de color y tema que no le afectan.
- **El fondo del reproductor Escena es la portada de la canción** y cambia con ella: se quedaba la foto del artista
  anterior. Las demás imágenes de YouTube Music también se actualizan ya.
- **El videoclip es el de la canción**: solo vale el oficial, no vídeos de aficionados con la letra o la portada quieta.
  Si no hay, queda la portada, y Ajustes → YouTube Music dice por qué no se ve.
- Las canciones sin álbum ya no dicen «Reproduciendo desde el álbum: Álbum desconocido»: sale de dónde suenan (la lista,
  el artista, el mix o el sencillo). Tampoco sale «Álbum desconocido» en la notificación, el widget, la tele ni el Recap.
- **El móvil enseña lo que suena en la tele** aunque se pusiera desde la tele con su mando, con anterior, pausa y
  siguiente. Antes solo salía si la música se había mandado desde el móvil. «Móvil» sigue en el móvil con la cola de la
  tele, en la misma canción y el mismo punto, y pausa la tele.
- En la cola de la tele, quitar, subir y bajar canciones ya se alcanzan con el mando.
- **La cola se maneja con el mando en la tele**: al abrirla, el foco va a la canción que suena, y cada canción lleva
  botones para subirla y bajarla (arrastrar no se puede con el mando).
- **El reproductor de la tele ya no se queda sin foco**: si lo enfocado desaparece (cambia la canción, se abre la letra
  o se vuelve de la cola), el foco vuelve al reproductor.
- **Con el mando ya se baja del buscador de Explorar a los resultados**: el foco se perdía al moverse la lista y volvía
  al buscador o a la barra lateral. «Buscar» en el teclado de la tele lleva a los resultados.
- **Sin el móvil conectado, la tele no enseña lo del móvil** (canciones, mixes, álbumes, listas ni lo escuchado desde
  él), que ni sonaba ni tenía portada: solo YouTube Music y lo creado en la tele. Vuelve en cuanto el móvil conecta.
- Ni el móvil ni la tele tienen ya la pestaña «Canciones», que repetía lo de Biblioteca (álbumes, artistas, listas y
  carpetas).
- **Ignis Tube TV vuelve a salir en «Tus aplicaciones» y vuelve a ir fluida**: los APK de prueba de la tele se
  compilaban sin los arreglos del 18 de diciembre (banner, perfil de compilación y fluidez).
- **En la tele no hay ahorro de datos ni «Solo con Wi-Fi»**: está siempre en la red de casa y, sin el móvil, todo sale de
  YouTube Music. Si se habían encendido, se ignoran.
- «Aleatorio» en la página de un artista mezcla sus cien canciones populares (y las tuyas), no solo las cinco de la
  página: antes, al acabarse esas cinco, entraba la radio y volvían a sonar sus éxitos al poco.
- La radio automática ya no añade otra versión de una canción que está en la cola (el videoclip de una que sonó como
  audio, «LUNA (Video Oficial)» tras «LUNA»), y la cola de un artista no lleva dos veces la misma (tu copia y la de
  YouTube).
- Explorar ya no se cierra al entrar cuando dos artistas que sigues comparten su último disco: sale una sola tarjeta con
  los dos.
- Volver atrás desde un artista o un disco a Explorar ya no repite la búsqueda: sale al momento y por donde ibas. Lo
  buscado en los últimos diez minutos no se vuelve a pedir.
- El teclado de Explorar se va al buscar, al elegir un resultado o al deslizar la lista.
- Los discos de varios artistas llevan a todos («Ver a Feid», «Ver a Alvaro Diaz»), no solo al principal, y en las
  novedades salen todos sus nombres.
- **Ignis Tube TV con el mando**: izquierda y derecha ya no cambian de pantalla (las pestañas se eligen en la barra
  lateral); al abrir o cerrar una pantalla o el reproductor, el foco va a ella, y con el reproductor abierto no se mueve a
  ciegas lo de detrás. Al entrar en la barra lateral el foco va a la pestaña en la que estás, y el buscador no abre el
  teclado solo al pasar por él.
- **El foco se ve desde el sofá**: lo enfocado se tiñe del color de acento con un borde grueso, también en botones,
  chips y tarjetas redondas, y en las listas lo enfocado se queda hacia el centro mientras la lista se mueve por debajo.
- **La barra lateral de la tele es más fina** y, al desplegarse, pasa por encima del contenido sin moverlo. Al elegir
  una pestaña se pliega sola y el foco pasa a la pantalla.
- **El foco ya no tapa lo enfocado**: en portadas, discos y artistas, la tarjeta encoge un poco dentro del aro en lugar
  de pintarlo encima (cortaba el texto y apagaba la portada), y el aro lleva una línea blanca para verse también sobre
  los botones azules del reproductor.
- **Ignis Tube TV aparece en «Tus aplicaciones»** de Google TV: su banner es ahora una imagen normal con el nombre de la
  app (antes solo se podía abrir desde Ajustes → Aplicaciones).
- Iconos que se dibujaban torcidos en algunas teles y móviles con Android antiguo: «Anterior» del reproductor, «Letra»,
  «Velocidad» y «Limpiar».
- **Portadas en la tele**: las del móvil se guardan en la tele y se ven aunque el móvil no esté; una petición que falla
  ya no deja la portada como «sin portada» hasta reiniciar, se vuelven a pedir cuando el móvil responde, y las de YouTube
  Music que no llegan se intentan otra vez al rato.
- Lo que se escucha de YouTube Music cuenta en las estadísticas: más escuchados, «Escuchado recientemente» y las radios
  de Inicio (antes solo contaba la música del móvil).
- Con el móvil bloqueado, tras la primera canción de YouTube Music (por ejemplo, en una radio) las siguientes ya no se
  paraban ni se saltaban: el Wi-Fi se quedaba dormido y la red se leía mal con la pantalla apagada.

### Rendimiento

- **Ignis Tube TV más fluida**: sin transiciones ni carrusel entre pantallas (con el mando se quedaban a medias, con dos
  pantallas superpuestas), sin desenfoques de cristal y con las animaciones pesadas apagadas en la tele, fondo del
  reproductor quieto e Inicio que no recarga el fondo con cada tarjeta por la que pasa el foco.
- **Ignis Tube TV prioriza la fluidez a arrancar rápido**: la app trae un perfil para que Android compile todo su
  código por adelantado, guarda en la tele todas las portadas del móvil en segundo plano y tiene más portadas en
  memoria, y se apagan en la tele las barritas de la canción que suena y los fundidos de portadas, chips y avisos.
- **Portadas más ligeras en la tele**: ocupan la mitad de memoria y suben antes a la pantalla, y las listas reutilizan
  mejor sus filas al recorrerlas con el mando.

[Sin publicar]: https://github.com/jrc191/ignis-tube-android/compare/v0.1.0-beta.1...HEAD
[0.1.0-beta.1]: https://github.com/jrc191/ignis-tube-android/releases/tag/v0.1.0-beta.1
