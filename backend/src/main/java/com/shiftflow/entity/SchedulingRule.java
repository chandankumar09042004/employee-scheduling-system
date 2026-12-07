package com.shiftflow.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "scheduling_rules")
public class SchedulingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", unique = true)
    private Department department;

    @Column(name = "min_rest_hours_between_shifts", nullable = false)
    private Integer minRestHoursBetweenShifts = 11;

    @Column(name = "max_consecutive_work_days", nullable = false)
    private Integer maxConsecutiveWorkDays = 6;

    @Column(name = "max_night_shifts_per_week", nullable = false)
    private Integer maxNightShiftsPerWeek = 2;

    @Column(name = "min_weekly_off_days", nullable = false)
    private Integer minWeeklyOffDays = 1;

    @Column(name = "enforce_skill_match", nullable = false)
    private Boolean enforceSkillMatch = true;

    @Column(name = "enforce_department_match", nullable = false)
    private Boolean enforceDepartmentMatch = true;

    @Column(name = "fairness_weight", nullable = false)
    private Integer fairnessWeight = 10;

    @Column(name = "preference_weight", nullable = false)
    private Integer preferenceWeight = 5;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public Integer getMinRestHoursBetweenShifts() { return minRestHoursBetweenShifts; }
    public void setMinRestHoursBetweenShifts(Integer v) { this.minRestHoursBetweenShifts = v; }
    public Integer getMaxConsecutiveWorkDays() { return maxConsecutiveWorkDays; }
    public void setMaxConsecutiveWorkDays(Integer v) { this.maxConsecutiveWorkDays = v; }
    public Integer getMaxNightShiftsPerWeek() { return maxNightShiftsPerWeek; }
    public void setMaxNightShiftsPerWeek(Integer v) { this.maxNightShiftsPerWeek = v; }
    public Integer getMinWeeklyOffDays() { return minWeeklyOffDays; }
    public void setMinWeeklyOffDays(Integer v) { this.minWeeklyOffDays = v; }
    public Boolean getEnforceSkillMatch() { return enforceSkillMatch; }
    public void setEnforceSkillMatch(Boolean v) { this.enforceSkillMatch = v; }
    public Boolean getEnforceDepartmentMatch() { return enforceDepartmentMatch; }
    public void setEnforceDepartmentMatch(Boolean v) { this.enforceDepartmentMatch = v; }
    public Integer getFairnessWeight() { return fairnessWeight; }
    public void setFairnessWeight(Integer v) { this.fairnessWeight = v; }
    public Integer getPreferenceWeight() { return preferenceWeight; }
    public void setPreferenceWeight(Integer v) { this.preferenceWeight = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
