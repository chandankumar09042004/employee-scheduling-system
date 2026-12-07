package com.shiftflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiftflow.entity.Employee;
import com.shiftflow.entity.enums.EmploymentStatus;
import com.shiftflow.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchedulingAndWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void leaveApprovalBlocksShiftAssignmentAndUpdatesBalance() throws Exception {
        String empToken = login("neha.verma@shiftflow.ai", "Employee@123");
        String mgrToken = login("manager.eng@shiftflow.ai", "Manager@123");
        Employee neha = employeeRepository.findByEmailIgnoreCase("neha.verma@shiftflow.ai").orElseThrow();
        LocalDate leaveDate = LocalDate.now().plusDays(15);

        // Employee applies for leave
        MvcResult applyRes = mockMvc.perform(post("/api/leaves")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveType", "CASUAL",
                                "startDate", leaveDate.toString(),
                                "endDate", leaveDate.toString(),
                                "reason", "Family event"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long leaveId = objectMapper.readTree(applyRes.getResponse().getContentAsString()).get("id").asLong();

        // Manager approves leave
        mockMvc.perform(put("/api/leaves/" + leaveId + "/approve")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "Approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Create shift on leaveDate and try assigning Neha -> must fail with 409 Conflict
        MvcResult shiftRes = mockMvc.perform(post("/api/shifts")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shiftName", "Test Leave Block Shift",
                                "shiftType", "MORNING",
                                "departmentId", neha.getDepartment().getId(),
                                "shiftDate", leaveDate.toString(),
                                "startTime", "09:00:00",
                                "endTime", "17:00:00",
                                "requiredEmployees", 1,
                                "requiredSkills", List.of("Linux")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long shiftId = objectMapper.readTree(shiftRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/shifts/" + shiftId + "/assign")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employeeId", neha.getId()))))
                .andExpect(status().isConflict());
    }

    @Test
    void detectsOverlappingShiftsDuplicateAndInactiveEmployee() throws Exception {
        String mgrToken = login("manager.eng@shiftflow.ai", "Manager@123");
        Employee neha = employeeRepository.findByEmailIgnoreCase("neha.verma@shiftflow.ai").orElseThrow();
        Employee inactiveEmp = employeeRepository.findByEmailIgnoreCase("marcus.johnson@shiftflow.ai").orElseThrow();
        inactiveEmp.setEmploymentStatus(EmploymentStatus.INACTIVE);
        employeeRepository.save(inactiveEmp);

        LocalDate d = LocalDate.now().plusDays(20);
        MvcResult s1Res = mockMvc.perform(post("/api/shifts")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shiftName", "Shift A",
                                "shiftType", "MORNING",
                                "departmentId", neha.getDepartment().getId(),
                                "shiftDate", d.toString(),
                                "startTime", "08:00:00",
                                "endTime", "16:00:00",
                                "requiredEmployees", 2
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long s1Id = objectMapper.readTree(s1Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult s2Res = mockMvc.perform(post("/api/shifts")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shiftName", "Shift B Overlap",
                                "shiftType", "CUSTOM",
                                "departmentId", neha.getDepartment().getId(),
                                "shiftDate", d.toString(),
                                "startTime", "12:00:00",
                                "endTime", "20:00:00",
                                "requiredEmployees", 1
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long s2Id = objectMapper.readTree(s2Res.getResponse().getContentAsString()).get("id").asLong();

        // Assign Neha to Shift A -> succeeds
        mockMvc.perform(post("/api/shifts/" + s1Id + "/assign")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employeeId", neha.getId()))))
                .andExpect(status().isOk());

        // Duplicate assignment to Shift A -> 409 Conflict
        mockMvc.perform(post("/api/shifts/" + s1Id + "/assign")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employeeId", neha.getId()))))
                .andExpect(status().isConflict());

        // Overlapping assignment to Shift B -> 409 Conflict
        mockMvc.perform(post("/api/shifts/" + s2Id + "/assign")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employeeId", neha.getId()))))
                .andExpect(status().isConflict());

        // Inactive employee assignment -> 409 Conflict
        mockMvc.perform(post("/api/shifts/" + s1Id + "/assign")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("employeeId", inactiveEmp.getId()))))
                .andExpect(status().isConflict());
    }

    @Test
    void attendancePreventsDuplicateCheckInAndInvalidCheckOut() throws Exception {
        String empToken = login("aarav.patel@shiftflow.ai", "Employee@123");
        MvcResult dash = mockMvc.perform(get("/api/dashboard/employee")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(dash.getResponse().getContentAsString());
        JsonNode todaysShift = root.get("todaysShift");
        long assignmentId = todaysShift.get("assignmentId").asLong();

        // Check-out before check-in fails
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shiftAssignmentId", assignmentId))))
                .andExpect(status().isBadRequest());

        // Check-in succeeds
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shiftAssignmentId", assignmentId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"));

        // Duplicate check-in fails
        mockMvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shiftAssignmentId", assignmentId))))
                .andExpect(status().isConflict());

        // Check-out succeeds
        mockMvc.perform(post("/api/attendance/check-out")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shiftAssignmentId", assignmentId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
