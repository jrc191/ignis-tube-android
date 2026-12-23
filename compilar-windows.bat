@echo off
chcp 65001 >nul
setlocal
rem Compila la app de Windows y la abre. Necesita Android Studio (JDK y SDK) y Git para Windows, con 7-Zip instalado.
rem Con «instalador» crea el .msi en escritorio\build\compose\binaries\main\msi.
set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "%JAVA_HOME%\bin\java.exe" (
  echo FALLO: falta Android Studio.
  exit /b 1
)
cd /d "%~dp0"
if not exist "escritorio\recursos\windows\libmpv-2.dll" "%ProgramFiles%\Git\bin\bash.exe" scripts/libmpv.sh || exit /b 1
if /i "%~1"=="instalador" (
  call gradlew.bat :escritorio:packageMsi
) else (
  call gradlew.bat :escritorio:run
)
