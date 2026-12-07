@echo off
REM Compiles the project with the JDK and creates dist\ITTechnicianToolbox.jar
setlocal
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac not found. Install JDK 21 and reopen this window. & pause & exit /b 1)
if exist out rmdir /s /q out
mkdir out
dir /s /b src\*.java > sources.txt
javac --release 21 -encoding UTF-8 -d out @sources.txt
if errorlevel 1 (
  echo Build FAILED.
  del sources.txt
  pause
  exit /b 1
)
del sources.txt
if not exist dist mkdir dist
jar --create --file dist\ITTechnicianToolbox.jar --main-class com.ittoolbox.Main -C out .
echo Build OK: dist\ITTechnicianToolbox.jar
