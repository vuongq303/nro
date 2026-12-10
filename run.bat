@echo off
setlocal DisableDelayedExpansion
pushd "%~dp0"
if errorlevel 1 (
    echo Khong mo duoc thu muc chua run.bat.
    pause
    exit /b 1
)

set "NRO_EXIT=1"
if not exist "Config.properties" (
    echo Thieu Config.properties trong thu muc chua run.bat.
    goto finish
)
if not exist "data\." (
    echo Thieu thu muc data cua may chu.
    goto finish
)

where.exe java.exe >nul 2>&1
if errorlevel 1 (
    echo Khong tim thay Java. Cai Java 17 tro len va them java.exe vao PATH.
    goto finish
)
set "NRO_JAVA_MAJOR="
for /f "tokens=2 delims==" %%V in ('java.exe -XshowSettings:properties -version 2^>^&1 ^| findstr.exe /c:"java.specification.version ="') do (
    for /f "tokens=1 delims=. " %%M in ("%%V") do set "NRO_JAVA_MAJOR=%%M"
)
if not defined NRO_JAVA_MAJOR (
    echo Khong doc duoc phien ban Java. Chay java -version de kiem tra.
    goto finish
)
if %NRO_JAVA_MAJOR% LSS 17 (
    echo Can Java 17 tro len. Phien ban Java hien tai: %NRO_JAVA_MAJOR%.
    goto finish
)

set "NRO_JAR=nro-admin.jar"
set "NRO_LIB=lib"
set "NRO_JDBC=mysql-connector-java-5.1.49.jar"
if exist "nro-admin-lib\." (
    set "NRO_LIB=nro-admin-lib"
    set "NRO_JDBC=nro-admin-lib/mysql-connector-java-5.1.49.jar"
)
if exist "%NRO_JAR%" goto bundled
if exist "nro-admin-lib\." (
    echo Thieu nro-admin.jar. Giai nen lai day du goi may chu moi.
    goto finish
)
if exist "nro-mysql84.jar" (
    set "NRO_JAR=nro-mysql84.jar"
    set "NRO_LIB=nro-mysql84-lib"
    set "NRO_JDBC=nro-mysql84-lib/mysql-connector-java-5.1.49.jar"
    goto bundled
)

if not exist "20.jar" (
    echo Thieu nro-admin.jar, nro-mysql84.jar hoac 20.jar trong thu muc chua run.bat.
    goto finish
)
if not exist "mysql-connector-java-5.1.49.jar" (
    echo Thieu mysql-connector-java-5.1.49.jar cua ban may chu 20.jar.
    goto finish
)
echo Dang chay may chu 20.jar.
java.exe -server -Dfile.encoding=UTF-8 -cp "mysql-connector-java-5.1.49.jar;20.jar" nro.models.server.ServerManager
set "NRO_EXIT=%ERRORLEVEL%"
goto stopped

:bundled
if not exist "%NRO_JDBC%" (
    echo Thieu %NRO_JDBC%. Kiem tra cac tep may chu.
    goto finish
)
for %%F in (
    HikariCP-5.1.0.jar
    apache-commons-lang.jar
    bson-5.1.3.jar
    gson-2.8.2.jar
    java-json.jar
    json-simple-1.1.jar
    log4j-1.2.17.jar
    lombok.jar
    mongodb-driver-core-5.1.3.jar
    mongodb-driver-sync-5.1.3.jar
    slf4j-api-2.0.0-alpha1.jar
    slf4j-simple-2.0.0-alpha1.jar
) do (
    if not exist "%NRO_LIB%\%%F" (
        echo Thieu %NRO_LIB%\%%F. Kiem tra cac tep may chu.
        goto finish
    )
)
echo Dang chay may chu %NRO_JAR%.
if "%NRO_JAR%"=="nro-admin.jar" (
    echo Dia chi quan tri mac dinh la http://127.0.0.1:8090/
    echo Cho dong Admin web hien o cua so nay truoc khi mo trinh duyet.
)
java.exe -server -Dfile.encoding=UTF-8 -cp "%NRO_JAR%;%NRO_JDBC%;%NRO_LIB%/*" nro.models.server.ServerManager
set "NRO_EXIT=%ERRORLEVEL%"

:stopped
echo May chu da dung. Ma thoat: %NRO_EXIT%.

:finish
popd
pause
exit /b %NRO_EXIT%
