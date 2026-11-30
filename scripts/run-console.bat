@echo off
setlocal
cd /d "%~dp0.."
if not exist out\com\stx\school\Main.class (
  echo Classes not found. Running build first...
  call scripts\build.bat || exit /b 1
)
echo.
java -Dfile.encoding=UTF-8 -cp "out;lib\mysql-connector-j-8.0.31.jar" com.stx.school.Main console
