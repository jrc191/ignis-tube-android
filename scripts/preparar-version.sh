#!/usr/bin/env bash
# Prepara una versión: sube versionName/versionCode y cierra la sección «Sin publicar» del CHANGELOG.
#   preparar-version.sh 0.2.0-beta.1
# Si «Sin publicar» está vacía, la rellena con los commits feat/fix/perf/refactor desde la versión anterior.
# No hace commit ni etiqueta: eso lo hace el workflow «Publicar versión» (o tú a mano).
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

VERSION="${1:?Uso: preparar-version.sh <versión, p. ej. 0.2.0-beta.1>}"
VERSION="${VERSION#v}"
if ! [[ "$VERSION" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)(-(beta|rc)\.([0-9]+))?$ ]]; then
  echo "Versión no válida: $VERSION (usa X.Y.Z, X.Y.Z-beta.N o X.Y.Z-rc.N)" >&2
  exit 1
fi
MAYOR=${BASH_REMATCH[1]} MENOR=${BASH_REMATCH[2]} PARCHE=${BASH_REMATCH[3]}
TIPO=${BASH_REMATCH[5]:-} N=${BASH_REMATCH[6]:-0}
if [ "$MENOR" -gt 99 ] || [ "$PARCHE" -gt 99 ] || [ "$N" -gt 49 ]; then
  echo "Menor y parche hasta 99, y beta/rc hasta 49 (no caben en versionCode)." >&2
  exit 1
fi
# versionCode crece siempre: beta.N < rc.N < final dentro de la misma X.Y.Z.
case "$TIPO" in
  beta) EXTRA=$N ;;
  rc) EXTRA=$((50 + N)) ;;
  *) EXTRA=99 ;;
esac
CODIGO=$((MAYOR * 1000000 + MENOR * 10000 + PARCHE * 100 + EXTRA))

if git rev-parse -q --verify "refs/tags/v$VERSION" >/dev/null; then
  echo "La etiqueta v$VERSION ya existe." >&2
  exit 1
fi
ANTERIOR=$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)

# La app del móvil y la de la tele llevan la misma versión.
GRADLE=reproductor/build.gradle.kts
GRADLE_TELE=tele/build.gradle.kts
# versionCode = (…codigoVersion…) ?: N: la CI numera los de prueba; N es el de las versiones publicadas.
CODIGO_ACTUAL=$(sed -nE 's/^[[:space:]]*versionCode = .*\?: ([0-9]+)$/\1/p' "$GRADLE")
if [ -z "$CODIGO_ACTUAL" ]; then
  echo "No se encuentra el versionCode en $GRADLE." >&2
  exit 1
fi
if [ "$CODIGO" -le "$CODIGO_ACTUAL" ]; then
  echo "versionCode $CODIGO no es mayor que el actual ($CODIGO_ACTUAL)." >&2
  exit 1
fi
sed -i -E \
  -e "s/^([[:space:]]*versionName = )\"[^\"]*\"/\1\"$VERSION\"/" \
  -e "s/^([[:space:]]*versionCode = .*\?: )[0-9]+$/\1$CODIGO/" "$GRADLE" "$GRADLE_TELE"

# Insignia de versión del README. Es fija porque shields.io no ve las releases de un repo privado.
# En las insignias de shields.io un guion se escribe doble.
sed -i -E "s#(img\.shields\.io/badge/versi%C3%B3n-)[^)]*-76F265#\1${VERSION//-/--}-76F265#" README.md

# ---- CHANGELOG ----
CL=CHANGELOG.md
FECHA=$(date +%F)
REPO_URL=$(sed -nE 's/^\[Sin publicar\]: (.*)\/compare\/.*/\1/p' "$CL")

pendiente=$(awk '/^## \[Sin publicar\]/{d=1;next} /^## \[/{d=0} d' "$CL" | grep -v '^[[:space:]]*$' || true)
if [ -z "$pendiente" ]; then
  generado=$(bash scripts/notas-commits.sh "${ANTERIOR:+$ANTERIOR..}HEAD")
  if [ -z "$generado" ]; then
    echo "No hay nada que publicar: «Sin publicar» está vacía y no hay commits feat/fix/perf/refactor." >&2
    git checkout -- "$GRADLE" "$GRADLE_TELE" README.md
    exit 1
  fi
else
  generado=""
fi

tmp=$(mktemp)
awk -v v="$VERSION" -v f="$FECHA" -v gen="$generado" '
  /^## \[Sin publicar\]/ {
    print; print ""; print "## [" v "] - " f
    if (gen != "") { print ""; print gen }
    next
  }
  /^\[Sin publicar\]: / { next }
  { print }
' "$CL" > "$tmp"
# Enlaces al pie: «Sin publicar» compara desde la nueva versión; la nueva, desde la anterior.
{
  sed -e :a -e '/^\n*$/{$d;N;ba' -e '}' "$tmp" | awk -v r="$REPO_URL" -v v="$VERSION" -v a="$ANTERIOR" '
    !hecho && /^\[[0-9]/ {
      print "[Sin publicar]: " r "/compare/v" v "...HEAD"
      if (a != "") print "[" v "]: " r "/compare/" a "...v" v
      else print "[" v "]: " r "/releases/tag/v" v
      hecho=1
    }
    { print }
    # Primera versión del repo: aún no hay enlaces de versiones, van al final.
    END {
      if (!hecho) {
        print ""
        print "[Sin publicar]: " r "/compare/v" v "...HEAD"
        print "[" v "]: " r "/releases/tag/v" v
      }
    }'
} > "$CL"
rm -f "$tmp"

echo "Versión $VERSION (versionCode $CODIGO), anterior: ${ANTERIOR:-ninguna}"
