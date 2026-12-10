#!/usr/bin/env bash
# Saca del CHANGELOG la sección de una versión, para las notas de la release de GitHub.
#   notas-version.sh 0.2.0-beta.1
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
v="${1:?Uso: notas-version.sh <versión>}"; v="${v#v}"
notas=$(awk -v v="$v" 'index($0, "## [" v "]") == 1 {d=1; next} /^## \[/ {d=0} d' CHANGELOG.md \
  | sed -e '/./,$!d' -e :a -e '/^\n*$/{$d;N;ba' -e '}')
if [ -z "$notas" ]; then
  echo "No hay sección [$v] en CHANGELOG.md" >&2
  exit 1
fi
printf '%s\n' "$notas"
enlace=$(sed -nE "s/^\[$v\]: (.*)/\1/p" CHANGELOG.md)
[ -n "$enlace" ] && printf '\n**Todos los cambios**: %s\n' "$enlace"
