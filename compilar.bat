@echo off
chcp 65001 >nul
setlocal
rem Compila Ignis Música (APK de depuración) con el JDK y el SDK de Android Studio.
rem Deja el APK en IgnisMusica.apk (ignorado por git) y el registro en compilar.log.
set "RAIZ=%~dp0"
set "LOG=%RAIZ%compilar.log"
set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

if not exist "%JAVA_HOME%\bin\java.exe" (
  echo No encuentro el JDK de Android Studio en "%JAVA_HOME%". > "%LOG%"
  echo FALLO: falta Android Studio. Mira compilar.log
  exit /b 1
)
if not exist "%ANDROID_HOME%\platforms" (
  echo No encuentro el SDK de Android en "%ANDROID_HOME%". > "%LOG%"
  echo FALLO: falta el SDK. Mira compilar.log
  exit /b 1
)

cd /d "%RAIZ%"
set "SDK_BARRAS=%ANDROID_HOME:\=/%"
> local.properties echo sdk.dir=%SDK_BARRAS%

echo Compilando Ignis Musica (la primera vez descarga Gradle y las librerias; puede tardar varios minutos)...
call gradlew.bat :reproductor:assembleDebug --stacktrace > "%LOG%" 2>&1
if errorlevel 1 (
  echo FALLO. Mira compilar.log
  exit /b 1
)
copy /y "reproductor\build\outputs\apk\debug\reproductor-debug.apk" "%RAIZ%IgnisMusica.apk" >nul
echo OK: %RAIZ%IgnisMusica.apk
