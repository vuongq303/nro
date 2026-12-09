@echo off
setlocal
if not exist "%~dp0nro-admin.jar" goto mysql84
call "%~dp0run.bat"
exit /b %ERRORLEVEL%

:mysql84
pushd "%~dp0" || exit /b 1
if not exist "nro-mysql84.jar" (
    echo Thieu nro-mysql84.jar tai "%CD%".
    goto missing
)
if not exist "nro-mysql84-lib\mysql-connector-java-5.1.49.jar" (
    echo Thieu thu muc thu vien nro-mysql84-lib tai "%CD%".
    goto missing
)
if not exist "Config.properties" (
    echo Thieu Config.properties tai "%CD%".
    goto missing
)
if not exist "data\." (
    echo Thieu thu muc data tai "%CD%".
    goto missing
)
echo Dang chay nro-mysql84.jar tai "%CD%".
java -server -Dfile.encoding=UTF-8 -cp "nro-mysql84.jar;nro-mysql84-lib/mysql-connector-java-5.1.49.jar;nro-mysql84-lib/*" nro.models.server.ServerManager
set "NRO_EXIT=%ERRORLEVEL%"
popd
pause
exit /b %NRO_EXIT%

:missing
echo Giai nen ca goi ZIP vao thu muc server hien co.
popd
pause
exit /b 1
