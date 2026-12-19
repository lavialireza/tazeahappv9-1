@echo off
setlocal
for %%I in ("%~dp0.") do set "APP_HOME=%%~fI"
set "GRADLE_VERSION=8.11.1"
if not "%GRADLE_USER_HOME%"=="" (set "BASE=%GRADLE_USER_HOME%") else (set "BASE=%USERPROFILE%\.gradle")
set "DIST=%BASE%\manual-wrapper\gradle-%GRADLE_VERSION%"
if exist "%DIST%\bin\gradle.bat" goto run
if not exist "%BASE%\manual-wrapper" mkdir "%BASE%\manual-wrapper"
set "ZIP=%BASE%\manual-wrapper\gradle-%GRADLE_VERSION%-bin.zip"
if not exist "%ZIP%" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -UseBasicParsing 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%ZIP%'"
  if errorlevel 1 exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -Force '%ZIP%' '%BASE%\manual-wrapper'"
if errorlevel 1 exit /b 1
:run
call "%DIST%\bin\gradle.bat" -p "%APP_HOME%" %*
exit /b %ERRORLEVEL%
