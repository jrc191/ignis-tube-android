#!/usr/bin/env bash
# Descarga libmpv (el reproductor nativo de la app de Windows) y la deja en escritorio/recursos/windows, de donde la coge el
# instalador. Va fijada a una compilación concreta y se comprueba su huella. Para subirla: cambia ARCHIVO y SHA256.
# En Windows, desde Git Bash. Necesita 7z.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

ARCHIVO=mpv-dev-x86_64-20261108-git-55d3feb45c.7z
SHA256=7c147cb7ceaba717414e782ef4398de728f679db6e86daaa8aeb175670cb7994
DESTINO=escritorio/recursos/windows

if [ -f "$DESTINO/libmpv-2.dll" ] && [ "$(cat "$DESTINO/.version" 2>/dev/null)" = "$ARCHIVO" ]; then
  echo "libmpv ya está: $ARCHIVO"
  exit 0
fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL --retry 5 --retry-all-errors -o "$tmp/mpv.7z" "https://downloads.sourceforge.net/project/mpv-player-windows/libmpv/$ARCHIVO"
echo "$SHA256  $tmp/mpv.7z" | sha256sum -c -
SIETE=$(command -v 7z || command -v 7za || echo "/c/Program Files/7-Zip/7z.exe")
"$SIETE" x -y -o"$tmp/mpv" "$tmp/mpv.7z" libmpv-2.dll > /dev/null
mkdir -p "$DESTINO"
cp "$tmp/mpv/libmpv-2.dll" "$DESTINO/"
echo "$ARCHIVO" > "$DESTINO/.version"
echo "libmpv lista: $ARCHIVO"
