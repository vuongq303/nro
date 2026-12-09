@ECHO OFF
echo Sever Se Tu Khoi Dong Lai Sau 5 Phut Nua...
timeout /t 300
if defined NRO_ADMIN_TOKEN if exist "%~dp0run-admin.bat" (
    call "%~dp0run-admin.bat"
    exit /b
)
call "%~dp0run.bat"
