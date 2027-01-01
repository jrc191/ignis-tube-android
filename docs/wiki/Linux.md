# Linux

Es la app de [Windows](Windows.md) en Linux: las mismas pantallas, estilos, ajustes y atajos, y la misma sesión con el móvil y la
tele. Esa página vale entera; aquí está lo que cambia.

Hace falta un PC de 64 bits (Intel o AMD) con una distribución de 2024 o posterior: Bazzite, Fedora, Ubuntu 24.04, Debian 13, Arch,
openSUSE Tumbleweed… Está probada en Bazzite.

## Instalar

```bash
curl -fsSL https://raw.githubusercontent.com/jrc191/ignis-tube-android/main/escritorio/linux/instalar.sh | bash
```

No pide contraseña ni toca el sistema, así que vale igual en Bazzite y las demás de solo lectura, sin `rpm-ostree`, Flatpak ni
contenedores. El programa queda en `~/.local/opt/ignis-tube` y sale en el menú de aplicaciones. Lleva dentro todo lo que necesita.

La versión de prueba, con lo último que se está preparando, se instala aparte y con sus propios datos:

```bash
curl -fsSL https://raw.githubusercontent.com/jrc191/ignis-tube-android/main/escritorio/linux/instalar.sh | CANAL=prueba bash
```

## Actualizar

Como en Windows: la app avisa, la descarga, se cierra unos segundos y se vuelve a abrir ya actualizada.

## Quitar

```bash
bash ~/.local/opt/ignis-tube/instalar.sh --quitar
```

Tus listas y ajustes se quedan en `~/.local/share/ignis-tube`. Con `--quitar --con-datos` se borran también.

## Con el escritorio

- **Teclas multimedia y auriculares**, y la tarjeta de lo que suena junto al volumen y en la pantalla de bloqueo. También maneja lo
  que suena en el móvil o en la tele.
- **Tema y color**: el modo oscuro y el color de acento son los de KDE o GNOME.
- **Botón derecho en el icono**: *Seguir escuchando*, *Tu mix*, *Tus favoritas* y *Buscar*.
- **Tamaño**: respeta la escala de la pantalla (125 %, 150 %…).
- **Al cerrar la ventana** sigue en la bandeja del sistema, con su menú. En GNOME hace falta la extensión *AppIndicator*, que Bazzite y
  Ubuntu ya traen; sin ella, al cerrar se cierra del todo.
- **Salida exclusiva (bit-perfect)** pide a PipeWire la tarjeta de sonido para ella sola.

## Si algo falla

`~/.local/opt/ignis-tube/bin/ignis-tube --comprobar` prueba el sonido, el vídeo y la conexión, y deja el resultado en
`~/.local/share/ignis-tube/datos/comprobacion.txt`.
