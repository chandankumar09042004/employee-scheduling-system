package com.shiftflow.entity;

import com.shiftflow.entity.enums.ShiftStatus;
import com.shiftflow.entity.enums.ShiftType;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shifts")
public class Shift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shift_code", nullable = false, unique = true, length = 40)
    private String shiftCode;

    @Column(name = "shift_name", nullable = false, length = 100)
    private String shiftName;

    @Enumerated(EnumType.STRING)
    @Column(name = "shift_type", nullable = false, length = 20)
    private ShiftType shiftType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_period_id")
    private SchedulePeriod schedulePeriod;

    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "crosses_midnight", nullable = false)
    private Boolean crossesMidnight = false;

    @Column(name = "break_duration_minutes", nullable = false)
    private Integer breakDurationMinutes = 30;

    @Column(name = "required_employees", nullable = false)
    private Integer requiredEmployees = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShiftStatus status = ShiftStatus.OPEN;

    @Column(length = 500)
    private String notes;

    @OneToMany(mappedBy = "shift", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ShiftRequiredSkill> requiredSkills = new ArrayList<>();

    @OneToMany(mappedBy = "shift", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ShiftAssignment> assignments = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public LocalDateTime getStartDateTime() {
        return LocalDateTime.of(shiftDate, startTime);
    }

    public LocalDateTime getEndDateTime() {
        boolean overnight = Boolean.TRUE.equals(crossesMidnight) || !endTime.isAfter(startTime);
        return LocalDateTime.of(overnight ? shiftDate.plusDays(1) : shiftDate, endTime);
    }

    public int getNetDurationMinutes() {
        long total = java.time.Duration.between(getStartDateTime(), getEndDateTime()).toMinutes();
        return (int) Math.max(0, total - (breakDurationMinutes != null ? breakDurationMinutes : 0));
    }

    public boolean isNightShift() {
        return shiftType == ShiftType.NIGHT
                || Boolean.TRUE.equals(crossesMidnight)
                || startTime.getHour() >= 20
                || startTime.getHour() < 5;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getShiftCode() { return shiftCode; }
    public void setShiftCode(String shiftCode) { this.shiftCode = shiftCode; }
    public String getShiftName() { return shiftName; }
    public void setShiftName(String shiftName) { this.shiftName = shiftName; }
    public ShiftType getShiftType() { return shiftType; }
    public void setShiftType(ShiftType shiftType) { this.shiftType = shiftType; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public SchedulePeriod getSchedulePeriod() { return schedulePeriod; }
    public void setSchedulePeriod(SchedulePeriod schedulePeriod) { this.schedulePeriod = schedulePeriod; }
    public LocalDate getShiftDate() { return shiftDate; }
    public void setShiftDate(LocalDate shiftDate) { this.shiftDate = shiftDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public Boolean getCrossesMidnight() { return crossesMidnight; }
    public void setCrossesMidnight(Boolean crossesMidnight) { this.crossesMidnight = crossesMidnight; }
    public Integer getBreakDurationMinutes() { return breakDurationMinutes; }
    public void setBreakDurationMinutes(Integer breakDurationMinutes) { this.breakDurationMinutes = breakDurationMinutes; }
    public Integer getRequiredEmployees() { return requiredEmployees; }
    public void setRequiredEmployees(Integer requiredEmployees) { this.requiredEmployees = requiredEmployees; }
    public ShiftStatus getStatus() { return status; }
    public void setStatus(ShiftStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public List<ShiftRequiredSkill> getRequiredSkills() { return requiredSkills; }
    public void setRequiredSkills(List<ShiftRequiredSkill> requiredSkills) { this.requiredSkills = requiredSkills; }
    public List<ShiftAssignment> getAssignments() { return assignments; }
    public void setAssignments(List<ShiftAssignment> assignments) { this.assignments = assignments; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
