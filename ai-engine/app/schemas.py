from datetime import date, datetime, time
from typing import List, Optional, Dict
from pydantic import BaseModel, Field


class AvailabilitySlot(BaseModel):
    day_of_week: str
    is_available: bool = True
    preferred_shift_type: str = "ANY"
    available_from: Optional[time] = None
    available_to: Optional[time] = None


class EmployeeInput(BaseModel):
    id: int
    full_name: str
    department_id: int
    skills: List[str] = Field(default_factory=list)
    shift_preference: str = "ANY"
    weekly_working_hours: int = 40
    employment_status: str = "ACTIVE"
    availability: List[AvailabilitySlot] = Field(default_factory=list)
    approved_leave_dates: List[date] = Field(default_factory=list)
    previous_night_shifts_count: int = 0
    consecutive_work_days_before_period: int = 0


class ShiftInput(BaseModel):
    id: int
    shift_name: str
    shift_type: str
    department_id: int
    shift_date: date
    start_time: time
    end_time: time
    crosses_midnight: bool = False
    break_duration_minutes: int = 30
    required_employees: int = 1
    required_skills: List[str] = Field(default_factory=list)


class ExistingAssignmentInput(BaseModel):
    employee_id: int
    shift_id: int
    shift_date: date
    start_datetime: datetime
    end_datetime: datetime
    net_minutes: int = 0
    is_night: bool = False


class SchedulingRulesInput(BaseModel):
    min_rest_hours_between_shifts: int = 11
    max_consecutive_work_days: int = 6
    max_night_shifts_per_week: int = 2
    min_weekly_off_days: int = 1
    enforce_skill_match: bool = True
    enforce_department_match: bool = True
    fairness_weight: int = 10
    preference_weight: int = 5


class ScheduleGenerationRequest(BaseModel):
    start_date: date
    end_date: date
    department_id: Optional[int] = None
    employees: List[EmployeeInput]
    shifts: List[ShiftInput]
    existing_assignments: List[ExistingAssignmentInput] = Field(default_factory=list)
    rules: SchedulingRulesInput = Field(default_factory=SchedulingRulesInput)
    time_limit_seconds: float = 10.0


class GeneratedAssignment(BaseModel):
    shift_id: int
    employee_id: int
    shift_date: date
    preference_matched: bool = False


class EmployeeFairnessMetric(BaseModel):
    employee_id: int
    full_name: str
    assigned_shifts: int
    assigned_hours: float
    night_shifts: int
    preferences_matched: int


class ConflictDiagnostic(BaseModel):
    code: str
    severity: str
    shift_id: Optional[int] = None
    shift_name: Optional[str] = None
    shift_date: Optional[date] = None
    message: str


class ScheduleGenerationResponse(BaseModel):
    feasible: bool
    solver_status: str
    optimization_score: Optional[float] = None
    solve_time_ms: int
    assignments: List[GeneratedAssignment] = Field(default_factory=list)
    fairness_metrics: List[EmployeeFairnessMetric] = Field(default_factory=list)
    diagnostics: List[ConflictDiagnostic] = Field(default_factory=list)
    summary: str


class CandidateAssignmentCheck(BaseModel):
    shift_id: int
    employee_id: int


class ScheduleValidationRequest(BaseModel):
    employees: List[EmployeeInput]
    shifts: List[ShiftInput]
    proposed_assignments: List[CandidateAssignmentCheck]
    existing_assignments: List[ExistingAssignmentInput] = Field(default_factory=list)
    rules: SchedulingRulesInput = Field(default_factory=SchedulingRulesInput)


class ScheduleValidationResponse(BaseModel):
    valid: bool
    violations: List[ConflictDiagnostic] = Field(default_factory=list)
