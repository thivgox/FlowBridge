@echo off
cd /d "%~dp0"

set "FLOWBRIDGE_VAULT=%USERPROFILE%\Vaults\FlowBridge-Vault"

"%USERPROFILE%\.jdks\openjdk-22.0.2\bin\java.exe" -jar "target\flowbridge-0.1.0-SNAPSHOT.jar"

set "CODIGO_SAIDA=%ERRORLEVEL%"

if /i not "%~1"=="--automatico" pause

exit /b %CODIGO_SAIDA%