# ShiftFlow AI — Windows Local Development Launcher
# Starts FastAPI AI Engine (8001), Spring Boot Backend (8080), and React Frontend (5173)
# Ensure MySQL 8+ is running on localhost:3306 (or start MySQL80 service first).

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

if (-not $env:JAVA_HOME) {
    if (Test-Path "C:\Program Files\Java\jdk-23") {
        $env:JAVA_HOME = "C:\Program Files\Java\jdk-23"
    }
}

$mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $mvnCmd) {
    $ideaMvn = "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2025.2.1\plugins\maven\lib\maven3\bin\mvn.cmd"
    if (Test-Path $ideaMvn) {
        $mvnCmd = $ideaMvn
    } else {
        Write-Error "Maven (mvn) not found in PATH or IntelliJ IDEA directory."
    }
}

Write-Host "Starting AI Scheduling Engine on http://localhost:8001 ..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\ai-engine'; .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001"

Write-Host "Starting Spring Boot Backend on http://localhost:8080 ..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$env:JAVA_HOME='$env:JAVA_HOME'; cd '$root\backend'; & '$mvnCmd' spring-boot:run -B"

Write-Host "Starting React Frontend on http://localhost:5173 ..." -ForegroundColor Cyan
Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$root\frontend'; npm.cmd run dev"

Write-Host "`nAll services launched!" -ForegroundColor Green
Write-Host "Frontend UI:   http://localhost:5173"
Write-Host "Backend API:   http://localhost:8080/swagger-ui.html"
Write-Host "AI Engine API: http://localhost:8001/docs"
