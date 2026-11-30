@echo off
setlocal
cd /d "%~dp0.."
echo ==========================================================
echo  SSH tunnel for the cloud MySQL database
echo  local 127.0.0.1:13306  --^>  47.109.105.254:3306
echo  Keep this window open while using the system.
echo  Close it or press Ctrl+C to shut the tunnel down.
echo ==========================================================
echo.
ssh -N -L 13306:127.0.0.1:3306 ^
    -i "lib\cloud-mysql.pem" ^
    -o StrictHostKeyChecking=no ^
    -o ServerAliveInterval=30 ^
    -o ExitOnForwardFailure=yes ^
    root@47.109.105.254
echo.
echo Tunnel closed.
pause
