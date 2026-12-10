# Forma de trabajo

## Ramas

- `main` es siempre publicable: solo entra por pull request y con la CI en verde.
- Cada tarea va en su rama, con el mismo tipo que sus commits:

  | Rama | Para |
  |---|---|
  | `feat/descripcion-corta` | Una función nueva |
  | `fix/descripcion-corta` | Un error |
  | `perf/…`, `refactor/…` | Rendimiento o reorganizar código sin cambiar lo que hace |
  | `docs/…`, `chore/…`, `ci/…`, `build/…` | Documentación, mantenimiento, CI o compilación |

- Cada push a cualquier rama compila un **APK de prueba** (Actions → CI → artefactos `IgnisMusica-prueba-N-optimizada`,
  para juzgar la fluidez, y `…-depuracion`), que se instala junto a la app de siempre sin tocar sus datos. El pull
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
  `copia`, `readme`, `release`.
- Un cambio incompatible (base de datos sin migración, copia de seguridad o contrato con la tele que rompe) lleva `!`:
  `feat(tele)!: contrato de red v2`.
- Asunto de 100 caracteres como mucho. Sin líneas `Co-Authored-By`.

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

1. Comprueba que «Sin publicar» del CHANGELOG está al día y que la CI de `main` está en verde.
2. Actions → **Publicar versión** → *Run workflow* sobre `main` → escribe la versión (`0.2.0-beta.1`).

El workflow sube `versionName` y `versionCode`, cierra «Sin publicar» con la fecha, pasa las pruebas, compila el APK
firmado (y comprueba que no lleva la clave de depuración), hace el commit `chore(release): versión X`, crea la
etiqueta `vX`, y publica la release de GitHub con el APK, su SHA-256 y las notas sacadas del CHANGELOG (las versiones
con `-beta`/`-rc` salen como *pre-release*).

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
[Convert]::ToBase64String([IO.File]::ReadAllBytes("ignis-musica.jks")) | gh secret set SIGNING_KEYSTORE_BASE64
gh secret set SIGNING_STORE_PASSWORD
gh secret set SIGNING_KEY_ALIAS
gh secret set SIGNING_KEY_PASSWORD
```

Usa siempre la misma clave: si cambia, Android no deja actualizar encima y hay que desinstalar.

También se puede publicar a mano en Windows con `publicar.bat` y `keystore.properties` (ver README).
