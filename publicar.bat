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
call gradlew.bat :reproductor:assembleRelease --stacktrace > "%LOG%" 2>&1
if errorlevel 1 (
  echo FALLO. Mira publicar.log
  exit /b 1
)
for /f "tokens=2 delims==" %%v in ('findstr /r /c:"versionName *=" reproductor\build.gradle.kts') do set "VER=%%~v"
set "VER=%VER: =%"
set "VER=%VER:"=%"
if not exist dist mkdir dist
set "APK=dist\IgnisMusica-v%VER%-arm64.apk"
copy /y "reproductor\build\outputs\apk\release\reproductor-release.apk" "%APK%" >nul
certutil -hashfile "%APK%" SHA256 | findstr /v ":" > "%APK%.sha256"
echo OK: %RAIZ%%APK%
