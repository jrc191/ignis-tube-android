#!/usr/bin/env bash
# Instala Ignis Tube en Linux, solo para tu usuario y sin permisos de administrador: vale también en Bazzite, Silverblue y las demás
# con el sistema de solo lectura. El programa queda en ~/.local/opt y se actualiza solo desde la propia app.
#
#   bash instalar.sh             instala la última versión (o la cambia por ella)
#   bash instalar.sh --quitar    la quita; tus listas y ajustes se quedan (con --con-datos, también se borran)
#   bash instalar.sh --paquete=ARCHIVO.tar.gz    instala uno ya descargado
#   bash instalar.sh --accesos   solo rehace la entrada del menú (lo usa la app al actualizarse)
set -euo pipefail

# «prueba» en el que publica la CI con cada cambio; «estable» en el de las versiones.
CANAL=${CANAL:-estable}
REPO=jrc191/ignis-tube-versiones
# En el que se publica junto a un paquete, su dirección: así no hay que preguntar a GitHub cuál es la última.
DIRECCION=

# Con un paquete ya descargado, lo dice su nombre; dentro del paquete, la carpeta.
case "${1:-}" in --paquete=*-prueba-*) CANAL=prueba ;; --paquete=*) CANAL=estable ;; esac
aqui=$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" 2>/dev/null && pwd || true)
case "$(ls "$aqui/bin" 2>/dev/null || true)" in ignis-tube) CANAL=estable ;; ignis-tube-prueba) CANAL=prueba ;; esac
if [ "$CANAL" = prueba ]; then nombre=ignis-tube-prueba; titulo="Ignis Tube Prueba"; datos=prueba; else nombre=ignis-tube; titulo="Ignis Tube"; datos=datos; fi

casa_datos=${XDG_DATA_HOME:-$HOME/.local/share}
programa="$HOME/.local/opt/$nombre"
entrada="$casa_datos/applications/$nombre.desktop"
icono="$casa_datos/icons/hicolor/scalable/apps/$nombre.svg"
# El de la bandeja, de un solo color: el escritorio lo pinta como los demás.
mono="$casa_datos/icons/hicolor/symbolic/apps/$nombre-symbolic.svg"

refrescar() {
  update-desktop-database "$casa_datos/applications" >/dev/null 2>&1 || true
  gtk-update-icon-cache -q -t "$casa_datos/icons/hicolor" >/dev/null 2>&1 || true
  for k in kbuildsycoca6 kbuildsycoca5; do if command -v $k >/dev/null; then $k >/dev/null 2>&1 || true; break; fi; done
}

accesos() {
  mkdir -p "$(dirname "$entrada")" "$(dirname "$icono")" "$HOME/.local/bin"
  cp "$programa/icono.svg" "$icono"
  mkdir -p "$(dirname "$mono")"; cp "$programa/$nombre-symbolic.svg" "$mono"
  ln -sf "$programa/bin/$nombre" "$HOME/.local/bin/$nombre"
  accion() { printf '\n[Desktop Action %s]\nName=%s\nExec="%s" --acceso=%s\n' "$1" "$2" "$programa/bin/$nombre" "$1"; }
  {
    cat <<FIN
[Desktop Entry]
Type=Application
Name=$titulo
GenericName=Reproductor de música
Comment=YouTube Music y tu música local, sincronizado con el móvil
Exec="$programa/bin/$nombre"
Icon=$nombre
Terminal=false
Categories=AudioVideo;Audio;Player;
Keywords=música;youtube;reproductor;letras;
StartupNotify=true
StartupWMClass=$nombre
Actions=SEGUIR;MIX;FAVORITAS;BUSCAR;
FIN
    accion SEGUIR "Seguir escuchando"; accion MIX "Tu mix"; accion FAVORITAS "Tus favoritas"; accion BUSCAR "Buscar"
  } > "$entrada"
  chmod 644 "$entrada"
  refrescar
}

cerrar() {
  pkill -f "^$programa/bin/$nombre" 2>/dev/null || return 0
  echo "Cerrando $titulo, que estaba abierta…"
  for _ in 1 2 3 4 5 6 7 8 9 10; do pgrep -f "^$programa/bin/$nombre" >/dev/null || return 0; sleep 0.5; done
  pkill -9 -f "^$programa/bin/$nombre" 2>/dev/null || true
}

bajar() { curl -fL --retry 3 --progress-bar -o "$2" "$1"; }

case "${1:-}" in
  --accesos) accesos; exit 0 ;;
  --quitar)
    cerrar
    rm -rf "$programa"; rm -f "$entrada" "$icono" "$mono" "$HOME/.local/bin/$nombre"; refrescar
    if [ "${2:-}" = --con-datos ]; then rm -rf "$casa_datos/ignis-tube/$datos"; echo "$titulo se ha quitado, con sus datos."
    else echo "$titulo se ha quitado. Tus listas y ajustes siguen en $casa_datos/ignis-tube/$datos."; fi
    exit 0 ;;
  ''|--paquete=*) ;;
  *) echo "No conozco «$1». Mira las primeras líneas de este archivo." >&2; exit 2 ;;
esac

[ "$(uname -m)" = x86_64 ] || { echo "Solo hay versión para procesadores Intel y AMD de 64 bits." >&2; exit 1; }
[ "$(id -u)" != 0 ] || [ -n "${PERMITIR_ROOT:-}" ] || { echo "Sin sudo: se instala para tu usuario." >&2; exit 1; }

obra=$(mktemp -d); trap 'rm -rf "$obra"' EXIT
paquete=${1:-}; paquete=${paquete#--paquete=}
if [ -z "$paquete" ]; then
  echo "Buscando la última versión…"
  api="https://api.github.com/repos/$REPO/releases"
  if [ -n "$DIRECCION" ] && [ "$CANAL" = prueba ]; then url=$DIRECCION
  elif [ "$CANAL" = prueba ]; then url=$(curl -fsSL --retry 3 "$api/tags/linux-prueba" | grep -o 'https://[^"]*-linux-prueba-[0-9]*\.tar\.gz' | head -n1 || true)
  else url=$(curl -fsSL --retry 3 "$api?per_page=30" | grep -o 'https://[^"]*-linux\.tar\.gz' | head -n1 || true); fi
  [ -n "$url" ] || { echo "Todavía no hay ninguna versión para Linux publicada en $REPO." >&2; exit 1; }
  echo "Descargando $(basename "$url")…"
  bajar "$url" "$obra/paquete.tar.gz"; paquete="$obra/paquete.tar.gz"
fi

mkdir -p "$HOME/.local/opt"
# Se prepara al lado y se cambia de golpe: si algo falla, sigue la que hubiera.
rm -rf "$programa.nueva"; mkdir "$programa.nueva"
tar -xzf "$paquete" -C "$programa.nueva" --strip-components=1
[ -x "$programa.nueva/bin/$nombre" ] || { rm -rf "$programa.nueva"; echo "El paquete está incompleto." >&2; exit 1; }
cerrar
rm -rf "$programa"; mv "$programa.nueva" "$programa"
accesos
echo "Listo: $titulo está en el menú de aplicaciones. Las versiones nuevas las avisa e instala la propia app."
