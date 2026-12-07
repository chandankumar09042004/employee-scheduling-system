# Database ER Diagram & Schema Reference

```mermaid
erDiagram
    users ||--o| employees : "authenticates"
    users ||--o{ notifications : "receives"
    departments ||--o{ employees : "contains"
    departments ||--o{ shifts : "owns"
    departments ||--o| scheduling_rules : "configures"
    departments ||--o{ schedule_periods : "scopes"
    employees ||--o{ employee_skills : "has"
    employees ||--o{ employee_availability : "declares"
    employees ||--o{ shift_assignments : "assigned"
    employees ||--o{ leave_balances : "tracks"
    employees ||--o{ leave_requests : "submits"
    employees ||--o{ attendance_records : "logs"
    schedule_periods ||--o{ shifts : "groups"
    schedule_periods ||--o{ shift_assignments : "contains"
    schedule_periods ||--o{ schedule_approvals : "audits"
    shifts ||--o{ shift_required_skills : "requires"
    shifts ||--o{ shift_assignments : "staffed_by"
    shift_assignments ||--o| attendance_records : "tracks"
    shift_assignments ||--o{ shift_swap_requests : "swapped_in"
```

## Key Relational Guarantees

- `uk_shift_employee (shift_id, employee_id)` prevents duplicate assignments to the same shift.
- `uk_attendance_assignment (shift_assignment_id)` prevents duplicate check-ins for a shift assignment.
- `uk_leave_balance (employee_id, leave_year, leave_type)` tracks annual leave quotas atomically.
- Composite indexes on `(shift_date, department_id)`, `(employee_id, status)`, `(employee_id, start_date, end_date)`, and `(user_id, is_read, created_at)` keep roster, conflict, leave, and notification queries fast.
