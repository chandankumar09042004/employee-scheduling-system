@echo off
setlocal
set "ROOT=%~dp0"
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

echo [1/3] Starting Python FastAPI AI Engine on http://localhost:8001 ...
start "ShiftFlow AI Engine" cmd /k "cd /d "%ROOT%ai-engine" && .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001"

echo [2/3] Starting Spring Boot Backend on http://localhost:8080 ...
start "ShiftFlow Spring Boot" cmd /k "set JAVA_HOME=%JAVA_HOME% && cd /d "%ROOT%backend" && "%MVN_CMD%" spring-boot:run -B"

echo [3/3] Starting React Frontend on http://localhost:5173 ...
start "ShiftFlow Frontend" cmd /k "cd /d "%ROOT%frontend" && npm.cmd run dev"

echo.
echo All services launching! Open http://localhost:5173 in your browser once backend says Started.
pause
