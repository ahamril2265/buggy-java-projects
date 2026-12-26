@echo off
rem ======================================================================
rem  Warehouse Fulfillment (Spring Boot) - start the whole debug environment
rem    the app (your code) + REST API + web UI    http://localhost:8780
rem    debugger for your IDE                      localhost:5005
rem    live reload, tests and exam timer          (in the web UI)
rem  Double-click this file, or run "start" in a terminal in this folder.
rem  Options:  start --no-browser     start --port 9300
rem  The first start downloads Spring Boot (needs internet once).
rem ======================================================================
setlocal
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
  echo Java was not found. Install a JDK 17 or newer and make sure it is on the PATH.
  pause
  exit /b 1
)

set "DEBUG=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005"
netstat -ano | findstr /r /c:":5005 .*LISTENING" >nul
if not errorlevel 1 (
  echo Port 5005 is already in use - starting WITHOUT the debugger.
  set "DEBUG="
)

set "OPTS=-Dfile.encoding=UTF-8"
:parse
if "%~1"=="" goto run
if /i "%~1"=="--no-browser" set "OPTS=%OPTS% -Dwarehouse.noBrowser=true"
if /i "%~1"=="--port" (
  set "OPTS=%OPTS% -Dwarehouse.port=%~2"
  shift
)
shift
goto parse

:run
echo Starting Warehouse Fulfillment (Spring Boot)...
call "%~dp0mvnw.cmd" -q spring-boot:run "-Dspring-boot.run.jvmArguments=%DEBUG% %OPTS%"
if errorlevel 1 pause
