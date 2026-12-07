package com.shiftflow.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "shift_required_skills", uniqueConstraints = {
        @UniqueConstraint(name = "uk_shift_req_skill", columnNames = {"shift_id", "skill_name"})
})
public class ShiftRequiredSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_id", nullable = false)
    private Shift shift;

    @Column(name = "skill_name", nullable = false, length = 80)
    private String skillName;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Shift getShift() { return shift; }
    public void setShift(Shift shift) { this.shift = shift; }
    public String getSkillName() { return skillName; }
    public void setSkillName(String skillName) { this.skillName = skillName; }
}
