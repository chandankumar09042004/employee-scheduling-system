-- =============================================================================
-- Reference Seed Data (Departments & Global Scheduling Rules)
-- User/Employee accounts are initialized via Spring Boot BootstrapDataRunner
-- using BCrypt password hashing and configured environment credentials.
-- =============================================================================

USE shift_scheduler_db;

INSERT INTO departments (code, name, description)
VALUES
  ('ENG', 'Engineering & SRE', 'Platform engineering, reliability, and 24/7 production operations'),
  ('SUP', 'Customer Support', 'Global omnichannel technical support and incident triage'),
  ('OPS', 'Logistics & Operations', 'Fulfillment, warehouse dispatch, and shift supervision'),
  ('HLT', 'Clinical Care Unit', '24/7 nursing, triage, and patient care coverage')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO scheduling_rules (
    department_id,
    min_rest_hours_between_shifts,
    max_consecutive_work_days,
    max_night_shifts_per_week,
    min_weekly_off_days,
    enforce_skill_match,
    enforce_department_match,
    fairness_weight,
    preference_weight
)
SELECT NULL, 11, 6, 2, 1, TRUE, TRUE, 10, 5
WHERE NOT EXISTS (SELECT 1 FROM scheduling_rules WHERE department_id IS NULL);
