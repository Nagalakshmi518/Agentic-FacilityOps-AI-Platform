package com.facilityops;

import com.facilityops.auth.Role;
import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.governance.AgentRecommendationRepository;
import com.facilityops.governance.AlertRepository;
import com.facilityops.maintenance.MaintenanceMlClient;
import com.facilityops.maintenance.MaintenanceMlClient.*;
import com.facilityops.maintenance.MaintenanceRecordRepository;
import com.facilityops.maintenance.WorkOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MaintenanceAgentIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private AssetRepository assetRepository;
    @Autowired private MaintenanceRecordRepository maintenanceRepository;
    @Autowired private WorkOrderRepository workOrderRepository;
    @Autowired private AlertRepository alertRepository;
    @Autowired private AgentExecutionLogRepository logRepository;
    @Autowired private AgentRecommendationRepository recommendationRepository;

    @MockitoBean
    private MaintenanceMlClient maintenanceMlClient;

    private UUID facilityId;
    private UUID assetId;

    @BeforeEach
    void setup() {
        recommendationRepository.deleteAll();
        logRepository.deleteAll();
        workOrderRepository.deleteAll();
        alertRepository.deleteAll();
        maintenanceRepository.deleteAll();
        assetRepository.deleteAll();
        facilityRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User(UUID.randomUUID(), "manager", "manager@test.local", passwordEncoder.encode("Password@123"), "Manager", Role.FACILITY_MANAGER));
        Facility f = facilityRepository.save(new Facility(
                UUID.randomUUID(), "TOWER-M1", "Maint Test Tower", "OFFICE_TOWER",
                "Bengaluru", "EC Phase 1", 100000.0, 5, 500, "ACTIVE"
        ));
        facilityId = f.getId();
        Asset a = assetRepository.save(new Asset(
                UUID.randomUUID(), f, "CHILLER-M1", "Chiller M1", "HVAC_CHILLER",
                "Plant", "Trane", 200.0, "OPERATIONAL", Instant.now()
        ));
        assetId = a.getId();
    }

    @Test
    void normalWarningAndHighRiskEquipmentLifecycle() throws Exception {
        String token = login("manager", "Password@123");

        // 1. Normal equipment case
        when(maintenanceMlClient.analyze(any())).thenReturn(Optional.of(new MaintAnalyzeResp(
                assetId.toString(), "CHILLER-M1", "HEALTHY", "LOW", 95.0,
                Map.of("final_rule_health_score", 95.0), "Rule method",
                0.04, false, 0.775, List.of(), List.of("Within normal ranges"),
                "ROUTINE_30D", false, false, "hist_gradient_boosting_balanced", "1.0.0",
                "Estimate only", List.of(new MaintRecItem(UUID.randomUUID().toString(), assetId.toString(), "CHILLER-M1", "LOW", "ROUTINE_30D", "Routine check", "All normal", false))
        )));

        mockMvc.perform(post("/api/v1/maintenance")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildPayload(1.5, 24.5, 35.0, 1550, 38.0, 40)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.riskLevel").value("LOW"))
                .andExpect(jsonPath("$.data.record.ruleHealthScore").value(95.0));

        assertThat(workOrderRepository.count()).isZero();
        assertThat(alertRepository.count()).isZero();

        // 2. Warning equipment case
        when(maintenanceMlClient.analyze(any())).thenReturn(Optional.of(new MaintAnalyzeResp(
                assetId.toString(), "CHILLER-M1", "DEGRADED", "MEDIUM", 74.0,
                Map.of("final_rule_health_score", 74.0), "Rule method",
                0.22, false, 0.775, List.of("High wear"), List.of("tool_wear_min above mean"),
                "SCHEDULE_WITHIN_14D", false, false, "hist_gradient_boosting_balanced", "1.0.0",
                "Estimate only", List.of(new MaintRecItem(UUID.randomUUID().toString(), assetId.toString(), "CHILLER-M1", "MEDIUM", "SCHEDULE_WITHIN_14D", "Inspect wear", "Schedule inspection", false))
        )));

        mockMvc.perform(post("/api/v1/maintenance")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildPayload(4.2, 26.0, 36.8, 1460, 52.0, 188)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.riskLevel").value("MEDIUM"));

        assertThat(assetRepository.findById(assetId).orElseThrow().getStatus()).isEqualTo("WARNING");

        // 3. High-risk / Critical equipment case -> raises alert + creates WorkOrder
        when(maintenanceMlClient.analyze(any())).thenReturn(Optional.of(new MaintAnalyzeResp(
                assetId.toString(), "CHILLER-M1", "FAULT_RISK", "CRITICAL", 38.5,
                Map.of("final_rule_health_score", 38.5), "Rule method",
                0.89, true, 0.775, List.of("Heat dissipation risk", "High tool wear"), List.of("Heat dissipation risk", "High tool wear"),
                "IMMEDIATE_WITHIN_24H", true, true, "hist_gradient_boosting_balanced", "1.0.0",
                "Failure risk is probabilistic and does not guarantee actual failure.",
                List.of(new MaintRecItem(UUID.randomUUID().toString(), assetId.toString(), "CHILLER-M1", "URGENT", "IMMEDIATE_WITHIN_24H", "Urgent inspection", "Inspect immediately", true))
        )));

        mockMvc.perform(post("/api/v1/maintenance")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buildPayload(8.6, 30.2, 38.1, 1290, 66.5, 230)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.riskLevel").value("CRITICAL"))
                .andExpect(jsonPath("$.data.alertsTriggered").value(1))
                .andExpect(jsonPath("$.data.workOrderCreated.source").value("AGENT_PREDICTION"));

        assertThat(assetRepository.findById(assetId).orElseThrow().getStatus()).isEqualTo("FAULT");
        assertThat(workOrderRepository.count()).isEqualTo(1);
        assertThat(alertRepository.count()).isEqualTo(1);

        mockMvc.perform(get("/api/v1/maintenance/health").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].assetTag").value("CHILLER-M1"))
                .andExpect(jsonPath("$.data[0].ruleHealthScore").value(38.5));
    }

    private String buildPayload(double vib, double air, double proc, int rpm, double torque, int wear) throws Exception {
        var req = new com.facilityops.maintenance.MaintenanceService.CreateMaintenanceRequest(
                facilityId, assetId, "PREDICTIVE", vib, air, proc, 6.2, rpm, torque, wear, 4200.0, 1, null, "SYNTHETIC_IOT"
        );
        return objectMapper.writeValueAsString(req);
    }

    private String login(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
