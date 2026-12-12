@echo off
setlocal
set "ROOT=%~dp0"
set "MYSQL_BIN=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe"
set "MYSQL_DATA=%LOCALAPPDATA%\shiftflow-mysql-data"

if "%JAVA_HOME%"=="" (
    if exist "C:\Program Files\Java\jdk-23" set "JAVA_HOME=C:\Program Files\Java\jdk-23"
)

set "MVN_CMD=mvn"
where mvn >nul 2>nul
if errorlevel 1 (
    if exist "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2025.2.1\plugins\maven\lib\maven3\bin\mvn.cmd" (
        set "MVN_CMD=C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2025.2.1\plugins\maven\lib\maven3\bin\mvn.cmd"
    )
)

echo [1/4] Checking MySQL on port 3306...
netstat -ano | findstr ":3306 " | findstr "LISTENING" >nul
if errorlevel 1 (
    if exist "%MYSQL_BIN%" (
        if not exist "%MYSQL_DATA%\mysql.ibd" (
            echo Initializing local MySQL data directory...
            if not exist "%MYSQL_DATA%" mkdir "%MYSQL_DATA%"
            "%MYSQL_BIN%" --no-defaults --initialize-insecure --datadir="%MYSQL_DATA%"
        )
        echo Starting MySQL 8.0 on 127.0.0.1:3306...
        start "ShiftFlow MySQL 8.0" cmd /k ""%MYSQL_BIN%" --no-defaults --datadir="%MYSQL_DATA%" --port=3306 --bind-address=127.0.0.1 --console"
        timeout /t 4 /nobreak >nul
    ) else (
        echo WARNING: MySQL 8.0 binary not found at "%MYSQL_BIN%". Ensure MySQL is running on port 3306.
    )
) else (
    echo MySQL is already listening on port 3306.
)

echo [2/4] Starting Python FastAPI AI Engine on http://localhost:8001 ...
start "ShiftFlow AI Engine" cmd /k "cd /d "%ROOT%ai-engine" && .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001"

echo [3/4] Starting Spring Boot Backend on http://localhost:8080 ...
start "ShiftFlow Spring Boot" cmd /k "set JAVA_HOME=%JAVA_HOME% && cd /d "%ROOT%backend" && "%MVN_CMD%" spring-boot:run -B"

echo [4/4] Starting React Frontend on http://localhost:5173 ...
start "ShiftFlow Frontend" cmd /k "cd /d "%ROOT%frontend" && npm.cmd run dev"

echo.
echo All 4 services are launching!
echo Wait ~10 seconds for Spring Boot to finish starting, then open:
echo   http://localhost:5173
echo.
pause
