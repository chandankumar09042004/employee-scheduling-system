# System Architecture — ShiftFlow AI

## Overview

ShiftFlow AI is a 4-tier enterprise full-stack system designed for automated workforce shift scheduling, constraint optimization, leave & swap governance, and real-time attendance tracking.

```mermaid
flowchart LR
    UI["React 18 SPA (Vite, Recharts, Axios)"] -->|REST + JWT + SSE| API["Spring Boot 3.4 (Java 21)"]
    API -->|JDBC / Hibernate / Flyway| DB["MySQL 8.0+"]
    API -->|REST JSON| AI["Python FastAPI + OR-Tools CP-SAT"]
```

## Components

1. **Frontend (`/frontend`)**
   - Built with React 18, React Router v6, Axios, Recharts, and Lucide Icons.
   - Connects via JWT Bearer authentication, automatically refreshes rosters/notifications over Server-Sent Events (`/api/events/stream`), and handles 401 session expiration cleanly.
   - Supports Light & Dark themes, responsive mobile cards for tables, interactive calendar views, skeleton loaders, confirmation modals, and toast notifications.

2. **Backend (`/backend`)**
   - Layered Spring Boot 3.4 application (`Controller -> Service -> Repository -> Entity -> DTO -> Mapper -> Security -> Exception -> Configuration`).
   - **Security**: Stateless JWT authentication (`HS256`), BCrypt password hashing, method & service-layer RBAC (`AccessControlService`) enforcing department isolation for `MANAGER` and self-only isolation for `EMPLOYEE`.
   - **Migrations**: Flyway (`V1__init_schema.sql`) validates and versions MySQL 8+ tables.
   - **Real-Time Events**: `NotificationService` persists notifications in MySQL and broadcasts live events over both SSE (`SseEmitter`) and STOMP WebSocket (`/ws`).

3. **AI Scheduling Engine (`/ai-engine`)**
   - FastAPI microservice running Google OR-Tools CP-SAT (`ortools.sat.python.cp_model`).
   - Enforces hard labor constraints (active status, department match, approved leaves, employee availability windows, no overlapping shifts, minimum rest hours, weekly working hour caps, weekly off days, max consecutive work days, max night shifts/week, required skill coverage).
   - Optimizes soft objectives (fair working hour distribution, fair night-shift balance, employee shift preferences).
   - Runs pre-flight checks and progressive constraint relaxation to explain exact causes when a schedule is infeasible.

4. **Database (`/database`)**
   - Normalized MySQL 8+ schema with 16 relational tables, foreign keys, unique constraints, and targeted composite indexes.
