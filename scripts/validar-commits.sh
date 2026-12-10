#!/usr/bin/env bash
# Comprueba que los mensajes de commit siguen Conventional Commits (ver CONTRIBUTING.md).
#   validar-commits.sh --mensaje <archivo>   valida un mensaje (lo usa el hook commit-msg)
#   validar-commits.sh <desde>..<hasta>      valida los commits de un rango (lo usa la CI)
set -euo pipefail

TIPOS='feat|fix|perf|refactor|docs|test|build|ci|chore|style|revert'
PATRON="^(${TIPOS})(\([a-z0-9áéíóúñ._/-]+\))?!?: [^ ].*$"
MAX=100

validar_asunto() {
  local asunto="$1" origen="$2"
  # Los commits que crea Git al fusionar o revertir se aceptan tal cual.
  if [[ "$asunto" =~ ^(Merge|Revert\ \") ]]; then return 0; fi
  if ! [[ "$asunto" =~ $PATRON ]]; then
    echo "✗ $origen: «$asunto»" >&2
    echo "  Formato: tipo(ámbito opcional): descripción   tipos: ${TIPOS//|/, }" >&2
    return 1
  fi
  if [ "${#asunto}" -gt "$MAX" ]; then
    echo "✗ $origen: el asunto pasa de $MAX caracteres (${#asunto})" >&2
    return 1
  fi
  if grep -qiE '^co-authored-by:' <<<"${3:-}"; then
    echo "✗ $origen: no se admiten líneas Co-Authored-By" >&2
    return 1
  fi
}

if [ "${1:-}" = "--mensaje" ]; then
  cuerpo=$(grep -v '^#' "$2")
  asunto=$(head -n1 <<<"$cuerpo")
  validar_asunto "$asunto" "mensaje" "$cuerpo"
  exit
fi

rango="${1:?Uso: validar-commits.sh <desde>..<hasta> | --mensaje <archivo>}"
fallos=0
while read -r sha; do
  [ -z "$sha" ] && continue
  validar_asunto "$(git log -1 --format=%s "$sha")" "${sha:0:7}" "$(git log -1 --format=%B "$sha")" || fallos=$((fallos + 1))
done < <(git rev-list --no-merges "$rango")

if [ "$fallos" -gt 0 ]; then
  echo "$fallos commit(s) no siguen el formato. Corrígelos con git rebase -i o git commit --amend." >&2
  exit 1
fi
echo "✓ Todos los commits de $rango siguen el formato."
