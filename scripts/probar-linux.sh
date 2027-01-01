#!/usr/bin/env bash
# Prueba el paquete de Linux como en el PC de cualquiera, dentro de un contenedor de Fedora (la base de Bazzite) y con un usuario normal:
# se instala, se comprueba que suena, se abre en una pantalla virtual y se quita. Con un segundo paquete, el anterior, también que la app
# se cambia sola por el nuevo.
#   bash scripts/probar-linux.sh paquete.tar.gz [anterior.tar.gz]
# Con IMAGEN se puede probar en otra: IMAGEN=ghcr.io/ublue-os/bazzite-nvidia:stable
set -euo pipefail
nuevo=$(readlink -f "$1"); viejo=$([ -n "${2:-}" ] && readlink -f "$2" || echo "$nuevo")
imagen=${IMAGEN:-registry.fedoraproject.org/fedora:43}
guion=$(cd "$(dirname "$0")/.." && pwd)/escritorio/linux/instalar.sh
salida=$(dirname "$nuevo")

# Lo que ya lleva cualquier escritorio y a la imagen pelada le falta.
montar() { printf 'FROM %s\nRUN dnf -y -q install xorg-x11-server-Xvfb xprop xwininfo ImageMagick dbus-daemon procps-ng util-linux tar gzip fontconfig dejavu-sans-fonts libXext libXrender libXtst libXi libXrandr libXcursor mesa-libGL mesa-libEGL mesa-dri-drivers alsa-lib pulseaudio-libs pipewire-libs libva libdrm playerctl xdg-utils glibc-langpack-es\nRUN useradd -m ana 2>/dev/null; [ -s /etc/machine-id ] || dbus-uuidgen > /etc/machine-id\n' "$imagen" | docker build ${DOCKER_ARGS:-} -q -t ignis-prueba-linux - > /dev/null; }
montar || { sleep 20; montar; }   # los repos de Fedora fallan de vez en cuando

obra=$(mktemp -d); trap 'rm -rf "$obra"' EXIT
cat > "$obra/dentro.sh" <<'FIN'
set -euo pipefail
bash /p/instalar.sh --paquete="$(ls /p/viejo/*.tar.gz)"
nombre=$(ls ~/.local/opt); exe=~/.local/opt/$nombre/bin/$nombre; datos=~/.local/share/ignis-tube/$([ "$nombre" = ignis-tube ] && echo datos || echo prueba)
test -L ~/.local/bin/$nombre; test -f ~/.local/share/applications/$nombre.desktop; test -f ~/.local/share/icons/hicolor/scalable/apps/$nombre.svg
if command -v desktop-file-validate > /dev/null; then desktop-file-validate ~/.local/share/applications/$nombre.desktop; fi
du -sh ~/.local/opt/$nombre

"$exe" --comprobar || true
cat "$datos/comprobacion.txt"; grep -q '^BIEN' "$datos/comprobacion.txt"

# Sin GLX: el controlador de NVIDIA de Bazzite, sin tarjeta, lo tumba.
Xvfb :9 -extension GLX -screen 0 1600x900x24 > /tmp/xvfb.txt 2>&1 & export DISPLAY=:9
for _ in $(seq 1 40); do xprop -root > /dev/null 2>&1 && break; sleep 0.5; done; xprop -root > /dev/null || { cat /tmp/xvfb.txt; exit 1; }
ventana() { xwininfo -root -tree | grep -i '"Ignis Tube' | head -n1 | awk '{print $1}'; }
esperar() { for _ in $(seq 1 90); do w=$(ventana); [ -n "$w" ] && return 0; sleep 1; done; echo "No se abre la ventana"; return 1; }
if [ -s /p/nuevo.tar.gz ]; then
  mkdir -p "$datos/shared_prefs"; echo '{"a":"s:b"}' > "$datos/shared_prefs/marca.json"
  cp /p/nuevo.tar.gz /tmp/actualizacion.tar.gz
  "$exe" --instalar=/tmp/actualizacion.tar.gz
  esperar || { cat "$datos/actualizacion/salida.txt"; exit 1; }
  pgrep -af -- --actualizada= > /dev/null || { echo "No se ha abierto como actualizada"; cat "$datos/actualizacion/salida.txt"; exit 1; }
  test -f "$datos/shared_prefs/marca.json"
  echo "Actualizada: $(grep -h -o 'ignis.ejecucion=.*' ~/.local/opt/$nombre/lib/app/$nombre.cfg)"
else "$exe" > /dev/null 2>&1 & esperar; fi
sleep 12
xprop -id "$w" WM_CLASS; xprop -id "$w" WM_CLASS | grep -q "\"$nombre\"" || { echo "La ventana no lleva el nombre de su acceso"; exit 1; }
playerctl -l; playerctl -p ignistube status || true
playerctl -l | grep -q ignistube || { echo "El escritorio no la ve como reproductor"; cat "$datos/actualizacion/salida.txt" || true; exit 1; }
import -window root /p/foto.png || true
bash ~/.local/opt/$nombre/instalar.sh --quitar
! test -e ~/.local/opt/$nombre; ! test -e ~/.local/share/applications/$nombre.desktop; test -d "$datos"
echo "BIEN: instalada, comprobada y quitada"
FIN
cp "$guion" "$obra/"; mkdir "$obra/viejo"; cp "$viejo" "$obra/viejo/"; if [ "$viejo" != "$nuevo" ]; then cp "$nuevo" "$obra/nuevo.tar.gz"; fi
chmod -R a+rwX "$obra"
docker run --rm --shm-size=512m --tmpfs /tmp:mode=1777,exec -v "$obra:/p:z" -u ana -e HOME=/home/ana -e LANG=es_ES.UTF-8 -w /home/ana ignis-prueba-linux dbus-run-session -- bash /p/dentro.sh
cp "$obra/foto.png" "$salida/" 2>/dev/null || true
