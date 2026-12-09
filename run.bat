@echo off
cd /d "%~dp0"
if not exist "mysql-connector-java-5.1.49.jar" (
    echo Thieu mysql-connector-java-5.1.49.jar trong thu muc chua run.bat
    pause
    exit /b 1
)
java -server -Dfile.encoding=UTF-8 -cp "mysql-connector-java-5.1.49.jar;20.jar" nro.models.server.ServerManager
pause