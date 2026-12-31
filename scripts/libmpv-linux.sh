#!/usr/bin/env bash
# Compila libmpv (el reproductor nativo de la app) para Linux y la deja en escritorio/recursos/linux con las bibliotecas que
# necesita, de donde la coge el paquete. La de las distribuciones arrastra más de 200 MB; esta lleva solo lo que usa la app. Lo que
# tiene cualquier escritorio (sonido, tarjeta gráfica, tipos de letra) no se incluye: se usa el del sistema.
# En Ubuntu 24.04. Con --dependencias instala antes lo que hace falta para compilar.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

FFMPEG=n8.1.3
MPV=v0.42.0
PLACEBO=v7.387.0
NVIDIA=n13.0.19.1   # las cabeceras para decodificar con tarjetas NVIDIA; con unas más nuevas haría falta un controlador más nuevo
DESTINO="$PWD/escritorio/recursos/linux"
SELLO="$FFMPEG $MPV $PLACEBO $NVIDIA $(sha256sum "$0" | cut -c1-12)"

if [ "${1:-}" = --dependencias ]; then
  sudo=$([ "$(id -u)" = 0 ] || echo sudo)
  $sudo apt-get update -qq
  $sudo apt-get install -y -qq build-essential git pkg-config meson ninja-build nasm patchelf python3-jinja2 \
    libx264-dev libdav1d-dev libssl-dev zlib1g-dev libass-dev libva-dev libdrm-dev libpipewire-0.3-dev libpulse-dev libasound2-dev > /dev/null
fi
if [ -f "$DESTINO/libmpv.so.2" ] && [ "$(cat "$DESTINO/.version" 2>/dev/null)" = "$SELLO" ]; then
  echo "libmpv ya está: $SELLO"
  exit 0
fi
obra=$(mktemp -d)
trap 'rm -rf "$obra"' EXIT
prefijo="$obra/listo"
export PKG_CONFIG_PATH="$prefijo/lib/pkgconfig:$prefijo/lib/x86_64-linux-gnu/pkgconfig"
bajar() { git -c advice.detachedHead=false clone -q --depth 1 --branch "$2" --recurse-submodules --shallow-submodules "https://github.com/$1" "$obra/$3"; }

bajar FFmpeg/nv-codec-headers "$NVIDIA" nvidia
make -s -C "$obra/nvidia" PREFIX="$prefijo" install

# Decodifica todo; codifica solo lo del vídeo que se comparte.
bajar FFmpeg/FFmpeg "$FFMPEG" ffmpeg
(cd "$obra/ffmpeg" && ./configure --prefix="$prefijo" --enable-gpl --enable-version3 --enable-static --disable-shared --enable-pic --disable-programs --disable-doc --disable-debug --extra-cflags=-w \
  --disable-autodetect --disable-encoders --enable-encoder=libx264,aac,pcm_s16le,pcm_f32le,png,mjpeg --disable-muxers --enable-muxer=mp4,mov,wav,null,image2 --disable-indevs --enable-indev=lavfi --disable-outdevs \
  --enable-libx264 --enable-libdav1d --enable-openssl --enable-zlib --enable-vaapi --enable-libdrm --enable-ffnvcodec --enable-nvdec --enable-cuvid > /dev/null)
make -s -C "$obra/ffmpeg" -j"$(nproc)" > /dev/null
make -s -C "$obra/ffmpeg" install > /dev/null

bajar haasn/libplacebo "$PLACEBO" placebo
meson setup "$obra/placebo/b" "$obra/placebo" --prefix "$prefijo" --libdir lib --buildtype release -Ddefault_library=static --auto-features disabled -Ddemos=false -Dtests=false > /dev/null
ninja -C "$obra/placebo/b" install > /dev/null

# «libavdevice» es para generar sonido e imagen (`av://lavfi`), que usan la comprobación y las pruebas.
# FFmpeg y libplacebo van dentro; lo demás, enlazado: que mpv pida también lo que piden ellos.
for pc in "$prefijo"/lib/pkgconfig/*.pc; do
  privadas=$(sed -n 's/^Libs.private: *//p' "$pc"); sed -i "s|^Libs: .*|& $privadas|" "$pc"
  piden=$(sed -n 's/^Requires.private: *//p' "$pc")
  if [ -n "$piden" ]; then if grep -q '^Requires:' "$pc"; then sed -i "s|^Requires:.*|& $piden|" "$pc"; else echo "Requires: $piden" >> "$pc"; fi; fi
done
sed -i 's/^Libs: .*/& -lstdc++/' "$prefijo/lib/pkgconfig/libplacebo.pc"   # tiene partes en C++ y no lo dice
bajar mpv-player/mpv "$MPV" mpv
meson setup "$obra/mpv/b" "$obra/mpv" --prefix "$prefijo" --libdir lib --buildtype release --auto-features disabled -Dlibmpv=true -Dcplayer=false -Dgpl=true \
  -Dlibavdevice=enabled -Dzlib=enabled -Diconv=enabled -Dpipewire=enabled -Dpulse=enabled -Dalsa=enabled -Dplain-gl=enabled -Dcuda-hwaccel=enabled -Dcuda-interop=enabled > "$obra/mpv.txt" || { tail -40 "$obra/mpv.txt"; exit 1; }
ninja -C "$obra/mpv/b" install > /dev/null

rm -rf "$DESTINO"; mkdir -p "$DESTINO"
cp "$(readlink -f "$prefijo/lib/libmpv.so.2")" "$DESTINO/libmpv.so.2"
# Lo del sistema: glibc y su familia, el sonido, la tarjeta gráfica, y lo que usan también las suyas (tipos de letra, glib): con dos
# versiones de la misma en el programa, fallaría.
sistema='^(ld-linux.*|lib(c|m|dl|pthread|rt|resolv|z|stdc\+\+|gcc_s|pipewire-.*|pulse.*|asound|va.*|drm.*|GL.*|EGL|X.*|xcb.*|wayland-.*|fontconfig|freetype|expat|dbus-1|harfbuzz|graphite2|fribidi|glib-2\.0|pcre2-8))\.so'
ldd "$DESTINO/libmpv.so.2" | awk '$3 ~ /^\// {print $1, $3}' | while read -r nombre ruta; do
  # Las que solo piden bibliotecas del sistema (libsystemd, libsndfile… de libpulse) tampoco van.
  [[ "$nombre" =~ $sistema ]] || echo "$nombre $ruta"
done > "$obra/deps.txt"
# Solo las que piden libmpv y las suyas, una a una: ldd mezcla también lo que necesitan las del sistema.
pendientes=(libmpv.so.2)
while [ ${#pendientes[@]} -gt 0 ]; do
  esta=${pendientes[0]}; pendientes=("${pendientes[@]:1}")
  for n in $(patchelf --print-needed "$DESTINO/$esta"); do
    ruta=$(awk -v n="$n" '$1 == n {print $2}' "$obra/deps.txt")
    if [ -n "$ruta" ] && [ ! -f "$DESTINO/$n" ]; then cp "$(readlink -f "$ruta")" "$DESTINO/$n"; pendientes+=("$n"); fi
  done
done
for f in "$DESTINO"/*.so*; do chmod 644 "$f"; strip --strip-unneeded "$f"; patchelf --set-rpath '$ORIGIN' "$f"; done
# Que cargue entera: un símbolo que falte no da error al compilar.
python3 -c 'import ctypes, os, sys; ctypes.CDLL(sys.argv[1], os.RTLD_NOW)' "$DESTINO/libmpv.so.2"
echo "$SELLO" > "$DESTINO/.version"
ls -la "$DESTINO"
echo "libmpv lista: $SELLO"
