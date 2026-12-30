# Forma de trabajo

## Ramas

- `main` es siempre publicable y está protegida: solo entra por pull request, con la CI en verde, por squash o rebase
  (historial lineal). No admite push directo ni force push. La rama se borra sola al fusionar.
- Cada tarea va en su rama, con el mismo tipo que sus commits:

  | Rama | Para |
  |---|---|
  | `feat/descripcion-corta` | Una función nueva |
  | `fix/descripcion-corta` | Un error |
  | `perf/…`, `refactor/…` | Rendimiento o reorganizar código sin cambiar lo que hace |
  | `docs/…`, `chore/…`, `ci/…`, `build/…` | Documentación, mantenimiento, CI o compilación |
  | `release/vX` | Una versión (la crea `scripts/nueva-version.sh`) |

- Si el cambio toca la app de Windows, el workflow **Windows** la prueba en un Windows de verdad y deja su instalador en
  `windows-prueba`, en el mismo sitio que los APK. Se llama «Ignis Tube Prueba» y guarda sus datos aparte.
- Cada push a cualquier rama compila un **APK de prueba** del móvil y otro de la tele, en las
  [versiones publicadas](https://github.com/jrc191/ignis-tube-versiones/releases) (`movil-prueba` y `tele-prueba`), que se instala junto a la app de siempre sin tocar sus datos. Se llama
  **«Tube Prueba»** y su icono va sobre fondo rojo con una insignia, para no confundirla con la de siempre. El pull
  request muestra los checks de ese push: no se vuelve a compilar al abrirlo.

## Commits

Formato [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/), en español:

```
tipo(ámbito): descripción breve en minúscula, sin punto final

Qué se ha hecho y por qué: la descripción de la tarea, en las líneas que haga falta.
```

| Tipo | Cuándo | Sección del CHANGELOG |
|---|---|---|
| `feat` | Función nueva para quien usa la app | Añadido |
| `fix` | Corrige un error | Corregido |
| `perf` | Va más rápido o gasta menos | Rendimiento |
| `refactor` | Reorganiza el código sin cambiar lo que hace | Cambiado |
| `docs` | Solo documentación | — |
| `test` | Pruebas | — |
| `build` | Gradle, dependencias, firma | — |
| `ci` | GitHub Actions | — |
| `chore` | Mantenimiento que no encaja en lo anterior | — |

- Ámbitos habituales: `motor`, `nucleo`, `mezcla`, `transiciones`, `analisis`, `descubrir`, `ui`, `widgets`, `tele`,
  `escritorio`, `copia`, `readme`, `release`.
- Un cambio incompatible (base de datos sin migración, copia de seguridad o contrato con la tele que rompe) lleva `!`:
  `feat(tele)!: contrato de red v2`.
- Asunto de 100 caracteres como mucho. Sin líneas `Co-Authored-By` de ningún tipo.
- **Los PR de Dependabot u otros bots se fusionan con rebase, no con squash**: al hacer squash de un commit de otro
  autor, GitHub añade por su cuenta `Co-authored-by: …` al mensaje, y la CI de `main` lo rechaza. Con rebase entra el
  commit tal cual. Los tuyos, como prefieras.

La CI rechaza los commits que no siguen el formato. Para que te avise antes, activa el hook una vez por clon:

```powershell
git config core.hooksPath .githooks
```

## CHANGELOG

[`CHANGELOG.md`](CHANGELOG.md) sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Lo que se note en la
app se apunta a mano en **«Sin publicar»**, en el mismo pull request, explicado para quien la usa. Si al publicar esa
sección está vacía, se rellena sola con los commits `feat`, `fix`, `perf` y `refactor` desde la versión anterior
(`scripts/notas-commits.sh`).

## Versiones

[Versionado semántico](https://semver.org/lang/es/): `X.Y.Z`, con previas `X.Y.Z-beta.N` y `X.Y.Z-rc.N`.
`versionCode` se calcula de la versión (`X·1 000 000 + Y·10 000 + Z·100 + extra`, con extra = N en beta, 50+N en rc
y 99 en la final), así que siempre crece.

## Publicar una versión

Como `main` solo cambia por pull request, una versión también es un PR:

1. Comprueba que «Sin publicar» del CHANGELOG está al día.
2. Desde Git Bash, con [GitHub CLI](https://cli.github.com) y la sesión iniciada:

   ```bash
   scripts/nueva-version.sh 0.3.0-beta.1
   ```

   Crea la rama `release/v0.3.0-beta.1`, sube `versionName` y `versionCode`, cierra «Sin publicar» con la fecha,
   actualiza la insignia del README, hace el commit `chore(release): versión 0.3.0-beta.1` y abre el PR con las notas.
3. Cuando la CI del PR esté en verde, fusiónalo.

Al entrar en `main`, el workflow **Publicar versión** ve que `versionName` aún no tiene etiqueta: pasa las pruebas,
compila los APK firmados (y comprueba que no llevan la clave de depuración), crea la etiqueta `vX` y publica la release
de GitHub con los APK, sus SHA-256 y las notas del CHANGELOG (las versiones con `-beta`/`-rc` salen como
*pre-release*). Con cualquier otro push a `main` no hace nada. Si una publicación falla, se reintenta desde Actions →
Publicar versión → *Run workflow*.

### Secretos de firma (una sola vez)

En Settings → Secrets and variables → Actions:

| Secreto | Contenido |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | El `.jks` de publicación en base64 |
| `SIGNING_STORE_PASSWORD` | Contraseña del almacén |
| `SIGNING_KEY_ALIAS` | Alias de la clave |
| `SIGNING_KEY_PASSWORD` | Contraseña de la clave |

Desde PowerShell, con [GitHub CLI](https://cli.github.com) (te pide cada contraseña sin mostrarla):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("ignis-tube.jks")) | gh secret set SIGNING_KEYSTORE_BASE64
gh secret set SIGNING_STORE_PASSWORD
gh secret set SIGNING_KEY_ALIAS
gh secret set SIGNING_KEY_PASSWORD
```

Usa siempre la misma clave: si cambia, Android no deja actualizar encima y hay que desinstalar.

También se puede publicar a mano en Windows con `publicar.bat` y `keystore.properties` (ver README).
