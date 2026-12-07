# REST API Documentation

Interactive Swagger UI & OpenAPI 3 specification are served automatically when the Spring Boot backend is running:
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs` (can be imported directly into Postman)
- **AI Engine Swagger UI**: `http://localhost:8001/docs`

## Endpoints Summary

### Authentication (`/api/auth`)
- `POST /api/auth/login` — Authenticate and receive JWT Bearer token
- `POST /api/auth/register` — Register a new employee account
- `POST /api/auth/logout` — Logout session
- `POST /api/auth/forgot-password` — Generate password reset token
- `POST /api/auth/reset-password` — Reset password using token
- `POST /api/auth/change-password` — Change authenticated user's password
- `GET /api/auth/me` — Get current user profile

### Departments & Rules (`/api/departments`, `/api/rules`)
- `GET /api/departments/public` — Public department list for registration
- `GET /api/departments` — List all departments
- `POST /api/departments`, `PUT /api/departments/{id}`, `DELETE /api/departments/{id}` — Admin CRUD
- `GET /api/rules`, `GET /api/rules/effective`, `PUT /api/rules` — Manage global & department scheduling constraints

### Employees (`/api/employees`)
- `GET /api/employees` — Search & filter (`search`, `departmentId`, `designation`, `skill`, `status`, `page`, `size`)
- `GET /api/employees/me`, `PUT /api/employees/me` — Employee self-service profile & weekly availability
- `GET /api/employees/colleagues` — Same-department active colleague list for swap selection
- `GET /api/employees/{id}`, `GET /api/employees/{id}/stats` — Employee profile & monthly shift/attendance stats
- `POST /api/employees`, `PUT /api/employees/{id}`, `DELETE /api/employees/{id}` — Admin/Manager scoped CRUD & deactivation

### Shifts & AI Scheduling (`/api/shifts`, `/api/scheduling`)
- `GET /api/shifts`, `POST /api/shifts`, `PUT /api/shifts/{id}`, `DELETE /api/shifts/{id}` — Shift CRUD
- `GET /api/shifts/{id}/check-conflict?employeeId=...` — Pre-check assignment constraints
- `POST /api/shifts/{id}/assign`, `DELETE /api/shifts/assignments/{assignmentId}` — Manual assignment with conflict prevention
- `POST /api/scheduling/generate` — Invoke FastAPI Google OR-Tools CP-SAT solver
- `GET /api/scheduling/periods`, `GET /api/scheduling/periods/{id}` — Inspect AI schedule preview, fairness metrics & conflict diagnostics
- `POST /api/scheduling/periods/{id}/approve` — Validate & persist approved AI roster into MySQL
- `POST /api/scheduling/periods/{id}/publish` — Publish roster & push real-time SSE/WebSocket notifications
- `GET /api/scheduling/roster` — Daily, weekly, monthly, department-wise, or employee-wise roster

### Leaves (`/api/leaves`), Shift Swaps (`/api/shift-swaps`), Attendance (`/api/attendance`)
- `POST /api/leaves`, `GET /api/leaves/my`, `GET /api/leaves/balances`, `GET /api/leaves/calendar`
- `GET /api/leaves`, `PUT /api/leaves/{id}/approve`, `PUT /api/leaves/{id}/reject`, `PUT /api/leaves/{id}/cancel`
- `POST /api/shift-swaps`, `GET /api/shift-swaps`, `PUT /api/shift-swaps/{id}/approve`, `PUT /api/shift-swaps/{id}/reject`
- `POST /api/attendance/check-in`, `POST /api/attendance/check-out`, `GET /api/attendance/my`, `GET /api/attendance/report`

### Dashboards & Real-Time Events
- `GET /api/dashboard/admin`, `GET /api/dashboard/employee`
- `GET /api/notifications`, `GET /api/notifications/unread-count`, `PUT /api/notifications/{id}/read`, `PUT /api/notifications/read-all`
- `GET /api/events/stream` (SSE real-time stream)
