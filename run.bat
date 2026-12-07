@echo off
REM Starts the app (builds it first if needed)
setlocal
cd /d "%~dp0"
where java >nul 2>nul || (echo Java not found. Install JDK 21 and reopen this window. & pause & exit /b 1)
if not exist dist\ITTechnicianToolbox.jar call build.bat
if not exist dist\ITTechnicianToolbox.jar exit /b 1
start "" javaw -jar dist\ITTechnicianToolbox.jar
