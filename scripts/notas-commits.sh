#!/usr/bin/env bash
# Agrupa los commits convencionales de un rango en secciones de Keep a Changelog (en español).
#   notas-commits.sh v0.1.0-beta.1..HEAD
set -euo pipefail
rango="${1:?Uso: notas-commits.sh <rango>}"

declare -A SECCION=([feat]="Añadido" [fix]="Corregido" [perf]="Rendimiento" [refactor]="Cambiado")
ORDEN=(incompatible feat refactor perf fix)
declare -A LINEAS

while IFS= read -r asunto; do
  if [[ "$asunto" =~ ^([a-z]+)(\(([^\)]+)\))?(!)?:\ (.+)$ ]]; then
    tipo=${BASH_REMATCH[1]} ambito=${BASH_REMATCH[3]} rompe=${BASH_REMATCH[4]} texto=${BASH_REMATCH[5]}
    texto="${texto^}${ambito:+ (${ambito})}"
    if [ -n "$rompe" ]; then LINEAS[incompatible]+="- $texto"$'\n'; fi
    if [ -n "${SECCION[$tipo]:-}" ]; then LINEAS[$tipo]+="- $texto"$'\n'; fi
  fi
done < <(git log --reverse --no-merges --format=%s "$rango")

primero=1
for t in "${ORDEN[@]}"; do
  [ -z "${LINEAS[$t]:-}" ] && continue
  [ $primero -eq 0 ] && echo
  if [ "$t" = incompatible ]; then echo "### Cambios incompatibles"; else echo "### ${SECCION[$t]}"; fi
  echo
  printf '%s' "${LINEAS[$t]}"
  primero=0
done
