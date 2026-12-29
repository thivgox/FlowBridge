@echo off
cd /d "%~dp0"

if not exist "dados\logs" mkdir "dados\logs"

echo [%date% %time%] Iniciando FlowBridge >> "dados\logs\flowbridge.log"

call inicializador.bat --automatico >> "dados\logs\flowbridge.log" 2>&1

set "CODIGO_SAIDA=%ERRORLEVEL%"

echo [%date% %time%] FlowBridge encerrado. Codigo: %CODIGO_SAIDA% >> "dados\logs\flowbridge.log"

exit /b %CODIGO_SAIDA%