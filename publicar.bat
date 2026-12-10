@echo off
chcp 65001 >nul
setlocal
rem Compila la versión publicable (release, firmada) de Ignis Música.
rem Necesita keystore.properties en esta carpeta (ver README, «Publicar una versión»).
rem Deja el APK en dist\ y su SHA-256 al lado; el registro va a publicar.log.
set "RAIZ=%~dp0"
set "LOG=%RAIZ%publicar.log"
set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

if not exist "%RAIZ%keystore.properties" (
  echo FALLO: falta keystore.properties. Mira el README.
  exit /b 1
)
if not exist "%JAVA_HOME%\bin\java.exe" (
  echo FALLO: falta el JDK de Android Studio en "%JAVA_HOME%".
  exit /b 1
)

cd /d "%RAIZ%"
set "SDK_BARRAS=%ANDROID_HOME:\=/%"
> local.properties echo sdk.dir=%SDK_BARRAS%

echo Compilando la versión release firmada...
call gradlew.bat :reproductor:assembleRelease -PporAbi --stacktrace > "%LOG%" 2>&1
if errorlevel 1 (
  echo FALLO. Mira publicar.log
  exit /b 1
)
for /f "tokens=2 delims==" %%v in ('findstr /r /c:"versionName *=" reproductor\build.gradle.kts') do set "VER=%%~v"
set "VER=%VER: =%"
set "VER=%VER:"=%"
if not exist dist mkdir dist
rem Un APK por arquitectura y el universal, con los mismos nombres que la publicación de GitHub.
for %%p in ("arm64-v8a arm64" "armeabi-v7a armv7" "x86_64 x86_64" "x86 x86" "universal universal") do (
  call :copiar %%~p || exit /b 1
)
echo OK: APK en %RAIZ%dist
exit /b 0

:copiar
set "APK=dist\IgnisMusica-v%VER%-%2.apk"
copy /y "reproductor\build\outputs\apk\release\reproductor-%1-release.apk" "%APK%" >nul || (
  echo FALLO: falta el APK de %1
  exit /b 1
)
certutil -hashfile "%APK%" SHA256 | findstr /v ":" > "%APK%.sha256"
exit /b 0
