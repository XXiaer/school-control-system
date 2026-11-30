@echo off
setlocal
cd /d "%~dp0.."
if not exist out mkdir out
if exist sources.txt del sources.txt
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -cp "lib\mysql-connector-j-8.0.31.jar" -d out @sources.txt
if errorlevel 1 (
  echo.
  echo [BUILD FAILED] check the errors above.
  exit /b 1
)
del sources.txt
echo.
echo [BUILD OK] classes are in out\
