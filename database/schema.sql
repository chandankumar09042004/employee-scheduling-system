-- =============================================================================
-- AI-Powered Employee Shift Scheduling & Roster Management System
-- MySQL 8+ Normalized Relational Schema
-- =============================================================================

CREATE DATABASE IF NOT EXISTS shift_scheduler_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE shift_scheduler_db;

-- 1. Users (Authentication & Role Credentials)
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    password_reset_token VARCHAR(255) NULL,
    password_reset_expires_at DATETIME NULL,
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'MANAGER', 'EMPLOYEE'))
) ENGINE=InnoDB;

CREATE INDEX idx_users_role ON users(role);
CREATE INDEX idx_users_reset_token ON users(password_reset_token);

-- 2. Departments
CREATE TABLE IF NOT EXISTS departments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(30) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description TEXT NULL,
    manager_employee_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_departments_code UNIQUE (code),
    CONSTRAINT uk_departments_name UNIQUE (name)
) ENGINE=InnoDB;

-- 3. Employees
CREATE TABLE IF NOT EXISTS employees (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_code VARCHAR(30) NOT NULL,
    user_id BIGINT NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30) NULL,
    department_id BIGINT NOT NULL,
    designation VARCHAR(100) NOT NULL,
    joining_date DATE NOT NULL,
    employment_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    shift_preference VARCHAR(20) NOT NULL DEFAULT 'ANY',
    weekly_working_hours INT NOT NULL DEFAULT 40,
    profile_picture_url VARCHAR(500) NULL,
    manager_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_employees_code UNIQUE (employee_code),
    CONSTRAINT uk_employees_user UNIQUE (user_id),
    CONSTRAINT uk_employees_email UNIQUE (email),
    CONSTRAINT fk_employees_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_employees_department FOREIGN KEY (department_id) REFERENCES departments(id),
    CONSTRAINT fk_employees_manager FOREIGN KEY (manager_id) REFERENCES employees(id) ON DELETE SET NULL,
    CONSTRAINT chk_employees_status CHECK (employment_status IN ('ACTIVE', 'ON_LEAVE', 'INACTIVE', 'TERMINATED')),
    CONSTRAINT chk_employees_pref CHECK (shift_preference IN ('MORNING', 'EVENING', 'NIGHT', 'GENERAL', 'ANY')),
    CONSTRAINT chk_employees_hours CHECK (weekly_working_hours BETWEEN 8 AND 80)
) ENGINE=InnoDB;

CREATE INDEX idx_employees_dept_status ON employees(department_id, employment_status);
CREATE INDEX idx_employees_manager ON employees(manager_id);
CREATE INDEX idx_employees_full_name ON employees(full_name);

ALTER TABLE departments
    ADD CONSTRAINT fk_departments_manager
    FOREIGN KEY (manager_employee_id) REFERENCES employees(id) ON DELETE SET NULL;

-- 4. Employee Skills
CREATE TABLE IF NOT EXISTS employee_skills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    skill_name VARCHAR(80) NOT NULL,
    proficiency_level VARCHAR(20) NOT NULL DEFAULT 'INTERMEDIATE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_employee_skill UNIQUE (employee_id, skill_name),
    CONSTRAINT fk_employee_skills_employee FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT chk_skill_proficiency CHECK (proficiency_level IN ('BEGINNER', 'INTERMEDIATE', 'EXPERT'))
) ENGINE=InnoDB;

CREATE INDEX idx_employee_skills_name ON employee_skills(skill_name);

-- 5. Employee Availability (Weekly Recurring Preferences)
CREATE TABLE IF NOT EXISTS employee_availability (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    day_of_week VARCHAR(15) NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    preferred_shift_type VARCHAR(20) NOT NULL DEFAULT 'ANY',
    available_from TIME NULL,
    available_to TIME NULL,
    CONSTRAINT uk_employee_day UNIQUE (employee_id, day_of_week),
    CONSTRAINT fk_availability_employee FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT chk_avail_day CHECK (day_of_week IN ('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY')),
    CONSTRAINT chk_avail_shift CHECK (preferred_shift_type IN ('MORNING','EVENING','NIGHT','GENERAL','ANY'))
) ENGINE=InnoDB;

-- 6. Scheduling Rules (Company-wide or Department-level)
CREATE TABLE IF NOT EXISTS scheduling_rules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    department_id BIGINT NULL,
    min_rest_hours_between_shifts INT NOT NULL DEFAULT 11,
    max_consecutive_work_days INT NOT NULL DEFAULT 6,
    max_night_shifts_per_week INT NOT NULL DEFAULT 2,
    min_weekly_off_days INT NOT NULL DEFAULT 1,
    enforce_skill_match BOOLEAN NOT NULL DEFAULT TRUE,
    enforce_department_match BOOLEAN NOT NULL DEFAULT TRUE,
    fairness_weight INT NOT NULL DEFAULT 10,
    preference_weight INT NOT NULL DEFAULT 5,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_rules_department UNIQUE (department_id),
    CONSTRAINT fk_rules_department FOREIGN KEY (department_id) REFERENCES departments(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 7. Schedule Periods (Roster Batches for AI Generation, Approval, Publishing)
CREATE TABLE IF NOT EXISTS schedule_periods (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    department_id BIGINT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'DRAFT',
    generated_by_ai BOOLEAN NOT NULL DEFAULT FALSE,
    solver_status VARCHAR(50) NULL,
    optimization_score DOUBLE NULL,
    conflict_report_json TEXT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_periods_department FOREIGN KEY (department_id) REFERENCES departments(id) ON DELETE SET NULL,
    CONSTRAINT fk_periods_created_by FOREIGN KEY (created_by_user_id) REFERENCES users(id),
    CONSTRAINT chk_periods_status CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PUBLISHED', 'ARCHIVED'))
) ENGINE=InnoDB;

CREATE INDEX idx_schedule_periods_dates ON schedule_periods(start_date, end_date);
CREATE INDEX idx_schedule_periods_dept_status ON schedule_periods(department_id, status);

-- 8. Shifts
CREATE TABLE IF NOT EXISTS shifts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shift_code VARCHAR(40) NOT NULL,
    shift_name VARCHAR(100) NOT NULL,
    shift_type VARCHAR(20) NOT NULL,
    department_id BIGINT NOT NULL,
    schedule_period_id BIGINT NULL,
    shift_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    crosses_midnight BOOLEAN NOT NULL DEFAULT FALSE,
    break_duration_minutes INT NOT NULL DEFAULT 30,
    required_employees INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    notes VARCHAR(500) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_shifts_code UNIQUE (shift_code),
    CONSTRAINT fk_shifts_department FOREIGN KEY (department_id) REFERENCES departments(id),
    CONSTRAINT fk_shifts_period FOREIGN KEY (schedule_period_id) REFERENCES schedule_periods(id) ON DELETE SET NULL,
    CONSTRAINT chk_shifts_type CHECK (shift_type IN ('MORNING', 'EVENING', 'NIGHT', 'GENERAL', 'CUSTOM')),
    CONSTRAINT chk_shifts_status CHECK (status IN ('OPEN', 'PARTIAL', 'FILLED', 'CANCELLED')),
    CONSTRAINT chk_shifts_req_emp CHECK (required_employees >= 1)
) ENGINE=InnoDB;

CREATE INDEX idx_shifts_date_dept ON shifts(shift_date, department_id);
CREATE INDEX idx_shifts_period ON shifts(schedule_period_id);

-- 9. Shift Required Skills
CREATE TABLE IF NOT EXISTS shift_required_skills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shift_id BIGINT NOT NULL,
    skill_name VARCHAR(80) NOT NULL,
    CONSTRAINT uk_shift_req_skill UNIQUE (shift_id, skill_name),
    CONSTRAINT fk_shift_skills_shift FOREIGN KEY (shift_id) REFERENCES shifts(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 10. Shift Assignments
CREATE TABLE IF NOT EXISTS shift_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shift_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    schedule_period_id BIGINT NULL,
    assignment_source VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED',
    assigned_by_user_id BIGINT NULL,
    notes VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_shift_employee UNIQUE (shift_id, employee_id),
    CONSTRAINT fk_assign_shift FOREIGN KEY (shift_id) REFERENCES shifts(id) ON DELETE CASCADE,
    CONSTRAINT fk_assign_employee FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT fk_assign_period FOREIGN KEY (schedule_period_id) REFERENCES schedule_periods(id) ON DELETE SET NULL,
    CONSTRAINT fk_assign_user FOREIGN KEY (assigned_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_assign_source CHECK (assignment_source IN ('MANUAL', 'AI_OPTIMIZED', 'SWAP')),
    CONSTRAINT chk_assign_status CHECK (status IN ('DRAFT', 'ASSIGNED', 'PUBLISHED', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_assign_employee_status ON shift_assignments(employee_id, status);
CREATE INDEX idx_assign_period ON shift_assignments(schedule_period_id);

-- 11. Schedule Approvals (Audit trail for AI & manual rosters)
CREATE TABLE IF NOT EXISTS schedule_approvals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    schedule_period_id BIGINT NOT NULL,
    action VARCHAR(20) NOT NULL,
    acted_by_user_id BIGINT NOT NULL,
    comments TEXT NULL,
    acted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_approvals_period FOREIGN KEY (schedule_period_id) REFERENCES schedule_periods(id) ON DELETE CASCADE,
    CONSTRAINT fk_approvals_user FOREIGN KEY (acted_by_user_id) REFERENCES users(id),
    CONSTRAINT chk_approvals_action CHECK (action IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'PUBLISHED'))
) ENGINE=InnoDB;

-- 12. Leave Balances
CREATE TABLE IF NOT EXISTS leave_balances (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    leave_year INT NOT NULL,
    leave_type VARCHAR(20) NOT NULL,
    total_days DOUBLE NOT NULL DEFAULT 0,
    used_days DOUBLE NOT NULL DEFAULT 0,
    pending_days DOUBLE NOT NULL DEFAULT 0,
    CONSTRAINT uk_leave_balance UNIQUE (employee_id, leave_year, leave_type),
    CONSTRAINT fk_leave_bal_emp FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT chk_leave_bal_type CHECK (leave_type IN ('CASUAL', 'SICK', 'EARNED', 'UNPAID'))
) ENGINE=InnoDB;

-- 13. Leave Requests
CREATE TABLE IF NOT EXISTS leave_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    leave_type VARCHAR(20) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days DOUBLE NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by_user_id BIGINT NULL,
    review_comment VARCHAR(500) NULL,
    reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_leave_req_emp FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT fk_leave_req_reviewer FOREIGN KEY (reviewed_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_leave_req_type CHECK (leave_type IN ('CASUAL', 'SICK', 'EARNED', 'UNPAID')),
    CONSTRAINT chk_leave_req_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_leave_req_emp_dates ON leave_requests(employee_id, start_date, end_date);
CREATE INDEX idx_leave_req_status ON leave_requests(status);

-- 14. Shift Swap Requests
CREATE TABLE IF NOT EXISTS shift_swap_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    requester_employee_id BIGINT NOT NULL,
    target_employee_id BIGINT NOT NULL,
    requester_assignment_id BIGINT NOT NULL,
    target_assignment_id BIGINT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    validation_summary TEXT NULL,
    reviewed_by_user_id BIGINT NULL,
    review_comment VARCHAR(500) NULL,
    reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_swap_requester FOREIGN KEY (requester_employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT fk_swap_target FOREIGN KEY (target_employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT fk_swap_req_assign FOREIGN KEY (requester_assignment_id) REFERENCES shift_assignments(id) ON DELETE CASCADE,
    CONSTRAINT fk_swap_tgt_assign FOREIGN KEY (target_assignment_id) REFERENCES shift_assignments(id) ON DELETE SET NULL,
    CONSTRAINT fk_swap_reviewer FOREIGN KEY (reviewed_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_swap_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_swap_status ON shift_swap_requests(status);
CREATE INDEX idx_swap_requester ON shift_swap_requests(requester_employee_id);
CREATE INDEX idx_swap_target ON shift_swap_requests(target_employee_id);

-- 15. Attendance Records
CREATE TABLE IF NOT EXISTS attendance_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    shift_assignment_id BIGINT NOT NULL,
    attendance_date DATE NOT NULL,
    check_in_time DATETIME NULL,
    check_out_time DATETIME NULL,
    worked_minutes INT NOT NULL DEFAULT 0,
    is_late BOOLEAN NOT NULL DEFAULT FALSE,
    late_minutes INT NOT NULL DEFAULT 0,
    is_early_departure BOOLEAN NOT NULL DEFAULT FALSE,
    early_departure_minutes INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'CHECKED_IN',
    notes VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_attendance_assignment UNIQUE (shift_assignment_id),
    CONSTRAINT fk_attendance_emp FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_assign FOREIGN KEY (shift_assignment_id) REFERENCES shift_assignments(id) ON DELETE CASCADE,
    CONSTRAINT chk_attendance_status CHECK (status IN ('CHECKED_IN', 'COMPLETED', 'ABSENT', 'HALF_DAY'))
) ENGINE=InnoDB;

CREATE INDEX idx_attendance_emp_date ON attendance_records(employee_id, attendance_date);

-- 16. Notifications
CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    message TEXT NOT NULL,
    notification_type VARCHAR(30) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    reference_type VARCHAR(50) NULL,
    reference_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_notifications_type CHECK (
        notification_type IN ('SHIFT_ASSIGNED', 'SHIFT_UPDATED', 'SCHEDULE_PUBLISHED', 'LEAVE_STATUS', 'SWAP_STATUS', 'ATTENDANCE', 'SYSTEM')
    )
) ENGINE=InnoDB;

CREATE INDEX idx_notifications_user_read ON notifications(user_id, is_read, created_at);
