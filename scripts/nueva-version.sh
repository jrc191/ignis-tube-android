#!/usr/bin/env bash
# Prepara una versión para publicarla: rama release/vX, versión y CHANGELOG cerrados, commit y pull request.
#   scripts/nueva-version.sh 0.3.0-beta.1
# Al fusionar el PR (con la CI en verde), el workflow «Publicar versión» compila los APK firmados, crea la etiqueta
# vX y la release de GitHub. Necesita GitHub CLI (gh) con sesión iniciada.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

VERSION="${1:?Uso: nueva-version.sh <versión, p. ej. 0.3.0-beta.1>}"
VERSION="${VERSION#v}"
RAMA="release/v$VERSION"

if [ -n "$(git status --porcelain)" ]; then
  echo "Hay cambios sin guardar: haz commit o guárdalos antes." >&2
  exit 1
fi
git fetch -q --tags origin
git switch -q main
git merge -q --ff-only origin/main
if git rev-parse -q --verify "refs/heads/$RAMA" >/dev/null || git ls-remote --exit-code -q origin "refs/heads/$RAMA" >/dev/null; then
  echo "La rama $RAMA ya existe." >&2
  exit 1
fi
git switch -q -c "$RAMA"

# Si falla (versión no válida, nada que publicar…), vuelve a main sin dejar la rama a medias.
if ! bash scripts/preparar-version.sh "$VERSION"; then
  git checkout -q -- .
  git switch -q main
  git branch -q -D "$RAMA"
  exit 1
fi

git add CHANGELOG.md README.md reproductor/build.gradle.kts tele/build.gradle.kts
git commit -q -m "chore(release): versión $VERSION" \
  -m "Sube versionName y versionCode, cierra «Sin publicar» del CHANGELOG y actualiza la insignia del README. Al fusionar, el workflow «Publicar versión» compila los APK firmados, crea la etiqueta v$VERSION y la release."
git push -q -u origin "$RAMA"

notas=$(bash scripts/notas-version.sh "$VERSION")
gh pr create --base main --head "$RAMA" --title "chore(release): versión $VERSION" --body "$(cat <<EOF
Al fusionar este PR se publica **Ignis Tube $VERSION**: APK firmados (arm64, armv7, x86_64, x86 y universal),
etiqueta \`v$VERSION\` y release de GitHub con estas notas.

---

$notas
EOF
)"
