@echo off
cd /d "%~dp0"

if not exist "dados\execucao" mkdir "dados\execucao"

type nul > "dados\execucao\parar.sinal"

if errorlevel 1 (
    echo Erro ao solicitar encerramento.
    pause
    exit /b 1
)

echo Encerramento do FlowBridge solicitado.
pause