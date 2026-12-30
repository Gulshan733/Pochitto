@echo off
title Pochitto
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo Java 17 or newer is needed. Install it with this command, then run this file again:
  echo.
  echo     winget install EclipseAdoptium.Temurin.21.JRE
  echo.
  pause
  exit /b 1
)
java -jar dist\pochitto.jar
pause
