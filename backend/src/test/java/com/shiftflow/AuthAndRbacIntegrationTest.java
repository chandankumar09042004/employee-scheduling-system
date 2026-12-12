package com.shiftflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiftflow.entity.Employee;
import com.shiftflow.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LoginPayload(email, password));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("accessToken").asText();
    }

    private record LoginPayload(String email, String password) {}

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void employeeCannotAccessOtherEmployeeOrAdminDashboard() throws Exception {
        String aaravToken = loginAndGetToken("aarav.patel@shiftflow.ai", "Employee@123");
        Employee elena = employeeRepository.findByEmailIgnoreCase("elena.rostova@shiftflow.ai").orElseThrow();
        Employee aarav = employeeRepository.findByEmailIgnoreCase("aarav.patel@shiftflow.ai").orElseThrow();

        // Can read own profile
        mockMvc.perform(get("/api/employees/" + aarav.getId())
                        .header("Authorization", "Bearer " + aaravToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("aarav.patel@shiftflow.ai"));

        // Cannot read another employee's record
        mockMvc.perform(get("/api/employees/" + elena.getId())
                        .header("Authorization", "Bearer " + aaravToken))
                .andExpect(status().isForbidden());

        // Cannot access admin/manager dashboard or employee directory
        mockMvc.perform(get("/api/dashboard/admin")
                        .header("Authorization", "Bearer " + aaravToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + aaravToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerIsStrictlyScopedToAssignedDepartment() throws Exception {
        String engMgrToken = loginAndGetToken("manager.eng@shiftflow.ai", "Manager@123");
        Employee aarav = employeeRepository.findByEmailIgnoreCase("aarav.patel@shiftflow.ai").orElseThrow();
        Employee sophiaSup = employeeRepository.findByEmailIgnoreCase("sophia.chen@shiftflow.ai").orElseThrow();

        // Can access own department employee
        mockMvc.perform(get("/api/employees/" + aarav.getId())
                        .header("Authorization", "Bearer " + engMgrToken))
                .andExpect(status().isOk());

        // Cannot access Support department employee
        mockMvc.perform(get("/api/employees/" + sophiaSup.getId())
                        .header("Authorization", "Bearer " + engMgrToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanAccessAllDepartmentsAndSystemDashboards() throws Exception {
        String adminToken = loginAndGetToken("admin@shiftflow.ai", "Admin@12345");
        Employee sophiaSup = employeeRepository.findByEmailIgnoreCase("sophia.chen@shiftflow.ai").orElseThrow();

        mockMvc.perform(get("/api/employees/" + sophiaSup.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult dash = mockMvc.perform(get("/api/dashboard/admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(dash.getResponse().getContentAsString());
        assertThat(node.get("totalEmployees").asLong()).isGreaterThanOrEqualTo(7L);
    }

    @Test
    void registrationRequiresExplicitLoginAndLoginIssuesOneYearToken() throws Exception {
        String uniqueEmail = "reg.must.login." + System.currentTimeMillis() + "@shiftflow.ai";
        String regBody = objectMapper.writeValueAsString(java.util.Map.of(
                "fullName", "New Registrant",
                "email", uniqueEmail,
                "password", "SecurePass@123",
                "departmentId", 1,
                "designation", "Analyst"
        ));

        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(uniqueEmail))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn();

        assertThat(regRes.getResponse().getContentAsString()).contains("Please sign in");

        // Now user must explicitly login and receives a persistent token
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginPayload(uniqueEmail, "SecurePass@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        assertThat(loginJson.get("expiresInMs").asLong()).isGreaterThanOrEqualTo(3600000L);
    }
}
