@echo off
echo May chu se tu khoi dong lai sau 5 phut nua...
timeout /t 300
call "%~dp0run.bat"
exit /b %ERRORLEVEL%
