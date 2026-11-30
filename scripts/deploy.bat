@echo off
setlocal
cd /d "%~dp0.."

set HOST=root@<SERVER_IP>
set KEY=lib\cloud-mysql.pem
set REMOTE=/opt/school-control-system
set PKG=%TEMP%\scs-app.tar.gz

echo [1/5] build
call scripts\build.bat
if errorlevel 1 exit /b 1

echo.
echo [2/5] pack
if exist "%PKG%" del "%PKG%"
tar czf "%PKG%" out web lib\mysql-connector-j-8.0.31.jar
if errorlevel 1 exit /b 1

echo.
echo [3/5] upload
scp -i "%KEY%" -o StrictHostKeyChecking=no "%PKG%" %HOST%:/opt/
if errorlevel 1 exit /b 1
scp -i "%KEY%" -o StrictHostKeyChecking=no config\db.server.properties %HOST%:%REMOTE%/config/db.properties
if errorlevel 1 exit /b 1

echo.
echo [4/5] restart service
ssh -i "%KEY%" -o StrictHostKeyChecking=no %HOST% "systemctl stop school-control.service; tar xzf /opt/scs-app.tar.gz -C %REMOTE%; rm -f /opt/scs-app.tar.gz; systemctl start school-control.service"
if errorlevel 1 exit /b 1

echo.
echo [5/5] health check
ssh -i "%KEY%" -o StrictHostKeyChecking=no %HOST% "sleep 4; systemctl is-active school-control.service; curl -s http://127.0.0.1/api/health; echo"
echo.
echo Deploy finished.
