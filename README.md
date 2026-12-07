# ShiftFlow AI — Employee Shift Scheduling & Roster Management System

A full-stack, production-style workforce scheduling and roster management platform powered by **React**, **Java 21 + Spring Boot 3**, **MySQL 8+**, and a **Python FastAPI + Google OR-Tools CP-SAT** constraint-optimization engine.

---

## Core Features

- **Role-Based Authentication & Authorization (JWT + BCrypt)**:
  - Three strictly enforced roles (`ADMIN`, `MANAGER`, `EMPLOYEE`) on both backend REST APIs and frontend routes.
  - Registration, Login, Logout, Forgot/Reset Password flow, Change Password, and automatic session expiration handling.
  - Managers are strictly scoped to their assigned department; Employees can only access their own records, rosters, leaves, attendance, and notifications.
- **Employee Management**:
  - Full CRUD + deactivation, search & multi-criteria filtering (department, designation, skill, status), pagination, skills & proficiency, weekly availability matrix, and monthly shift/attendance statistics.
- **Shift Scheduling & Live Roster**:
  - Morning, Evening, Night, General, and Custom shifts (including overnight shifts crossing midnight).
  - Interactive Calendar View, Daily/Weekly/Monthly/Department/Employee roster views.
  - Real-time conflict prevention (duplicate assignments, approved leaves, overlapping shifts, minimum rest period violations, weekly hour caps, inactive employees).
- **AI-Powered Automatic Scheduling (Google OR-Tools CP-SAT)**:
  - Generates optimal shift rosters honoring approved leaves, required skills, department matching, availability windows, minimum rest periods, weekly hour limits, max consecutive days, weekly off days, and night-shift limits.
  - Fairly distributes total working hours and night shifts while respecting employee shift preferences.
  - Provides actionable infeasibility diagnostics via progressive constraint relaxation when no valid schedule exists.
  - Draft preview -> Manager/Admin approval -> Live publishing workflow with MySQL persistence and audit trail.
- **Leave Management & Shift Swaps**:
  - Casual, Sick, Earned, and Unpaid leaves with balance tracking, leave calendar, and Manager approval/rejection.
  - Automated constraint-validated Shift Swap proposals and Manager approvals.
- **Attendance Management**:
  - Shift-linked check-in and check-out with late arrival & early departure detection, worked-hour calculation, duplicate check-in prevention, and CSV exportable monthly reports.
- **Real-Time Updates & Modern SaaS UI**:
  - Live SSE (`/api/events/stream`) + WebSocket (`/ws`) push notifications and instant roster updates.
  - Responsive dashboard cards, Recharts analytics, light/dark mode, skeleton loaders, confirmation dialogs, toast alerts, and mobile card tables.

---

## Project Structure

```text
employee-scheduling-system/
├── ai-engine/                 # Python FastAPI + Google OR-Tools CP-SAT solver
├── backend/                   # Java 21 Spring Boot 3 REST API + Flyway + JPA
├── database/                  # MySQL 8+ schema.sql & seed.sql
├── docs/                      # Architecture, Database ER Diagram, API Documentation
├── frontend/                  # React 18 + Vite + Recharts responsive SaaS UI
├── docker-compose.yml         # Full-stack containerized deployment
├── start-dev.ps1              # Windows local launcher script
└── .env.example               # Environment variable template
```

---

## Environment Configuration

Copy `.env.example` to `.env` (or export environment variables before running):

```env
DB_HOST=localhost
DB_PORT=3306
DB_NAME=shift_scheduler_db
DB_USER=root
DB_PASSWORD=your_mysql_password
JWT_SECRET=ShiftFlowEnterpriseJwtSecretKeyForHS256Signing2026ChangeInProd!
AI_ENGINE_URL=http://localhost:8001
BOOTSTRAP_ADMIN_EMAIL=admin@shiftflow.ai
BOOTSTRAP_ADMIN_PASSWORD=Admin@12345
BOOTSTRAP_DEMO_SEED=true
```

---

## Setup & Run Instructions

### Option 1: Docker Compose (All Services)

```bash
docker compose up --build -d
```

- Frontend: `http://localhost:3000`
- Backend Swagger UI: `http://localhost:8080/swagger-ui.html`
- AI Engine Docs: `http://localhost:8001/docs`

### Option 2: Local Development (Windows / macOS / Linux)

#### 1. Database Setup (MySQL 8+)
Ensure MySQL 8+ is running on `localhost:3306`. Flyway automatically creates/validates tables in `shift_scheduler_db` on backend startup, or you can manually execute:
```bash
mysql -u root -p < database/schema.sql
```

#### 2. Start Python AI Scheduling Engine (`port 8001`)
```bash
cd ai-engine
python -m venv .venv
# Windows: .\.venv\Scripts\activate  |  Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --host 127.0.0.1 --port 8001
```

#### 3. Start Java 21 Spring Boot Backend (`port 8080`)
```bash
cd backend
mvn spring-boot:run
```

#### 4. Start React Frontend (`port 5173`)
```bash
cd frontend
npm install
npm run dev
```

Or on Windows PowerShell, run `.\start-dev.ps1` after setting up the MySQL server and `.venv`.

---

## Demo & Bootstrap Accounts

When `BOOTSTRAP_DEMO_SEED=true` and the database `users` table is empty, Spring Boot initializes the Admin account (using `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD`) along with starter departments, shifts, and sample staff in MySQL using BCrypt password hashing:

| Role | Email | Password | Scope |
|---|---|---|---|
| **ADMIN** | `admin@shiftflow.ai` | `Admin@12345` | Full company access |
| **MANAGER** | `manager.eng@shiftflow.ai` | `Manager@123` | Engineering & SRE Department |
| **MANAGER** | `manager.sup@shiftflow.ai` | `Manager@123` | Customer Support Department |
| **EMPLOYEE** | `aarav.patel@shiftflow.ai` | `Employee@123` | Personal shifts, leaves, swaps, attendance |

> **Production Note**: Set `BOOTSTRAP_DEMO_SEED=false` and override `BOOTSTRAP_ADMIN_PASSWORD` and `JWT_SECRET` via environment variables before deploying.

---

## Testing

### AI Engine (Pytest)
```bash
cd ai-engine
.\.venv\Scripts\python.exe -m pytest -v
```

### Spring Boot Backend (JUnit 5 + Mockito + MockMvc)
```bash
cd backend
mvn test
```

### React Frontend (Vitest + React Testing Library)
```bash
cd frontend
npm test
npm run build
```

---

## Documentation Links

- [System Architecture](docs/ARCHITECTURE.md)
- [Database ER Diagram](docs/DATABASE_ER_DIAGRAM.md)
- [REST API Reference](docs/API_DOCUMENTATION.md)
