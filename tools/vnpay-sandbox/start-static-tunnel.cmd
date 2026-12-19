@echo off
cd /d "%~dp0..\.."
node tools\vnpay-sandbox\static-tunnel.cjs Start
exit /b %errorlevel%
