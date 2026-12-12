package com.facilityops;

import com.facilityops.auth.Role;
import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.cost.CostMlClient;
import com.facilityops.cost.CostMlClient.CostAnalyzeResp;
import com.facilityops.cost.CostReport;
import com.facilityops.cost.CostReportRepository;
import com.facilityops.energy.EnergyMlClient;
import com.facilityops.energy.EnergyMlClient.*;
import com.facilityops.energy.EnergyUsage;
import com.facilityops.energy.EnergyUsageRepository;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.governance.AgentRecommendationRepository;
import com.facilityops.governance.AlertRepository;
import com.facilityops.intelligence.AgentStatusTracker;
import com.facilityops.maintenance.MaintenanceMlClient;
import com.facilityops.maintenance.MaintenanceMlClient.*;
import com.facilityops.maintenance.MaintenanceRecord;
import com.facilityops.maintenance.MaintenanceRecordRepository;
import com.facilityops.occupancy.OccupancyMlClient;
import com.facilityops.occupancy.OccupancyMlClient.OccupancyAnalyzeResp;
import com.facilityops.occupancy.OccupancyRecord;
import com.facilityops.occupancy.OccupancyRecordRepository;
import com.facilityops.securityevents.SecurityEvent;
import com.facilityops.securityevents.SecurityEventRepository;
import com.facilityops.securityevents.SecurityMlClient;
import com.facilityops.securityevents.SecurityMlClient.SecurityAnalyzeResp;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.intelligence.retry-max-attempts=3",
        "app.intelligence.retry-backoff-ms=10",
        "app.alerts.email.enabled=true",
        "app.alerts.email.recipients=ops@facilityops.local",
        "spring.mail.host=smtp.example.local"
})
class CentralIntelligenceOrchestrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private AssetRepository assetRepository;
    @Autowired private EnergyUsageRepository energyRepository;
    @Autowired private MaintenanceRecordRepository maintenanceRepository;
    @Autowired private OccupancyRecordRepository occupancyRepository;
    @Autowired private SecurityEventRepository securityRepository;
    @Autowired private CostReportRepository costRepository;
    @Autowired private AlertRepository alertRepository;
    @Autowired private AgentExecutionLogRepository logRepository;
    @Autowired private AgentRecommendationRepository recommendationRepository;
    @Autowired private AgentStatusTracker statusTracker;

    @MockitoBean private EnergyMlClient energyClient;
    @MockitoBean private MaintenanceMlClient maintenanceClient;
    @MockitoBean private OccupancyMlClient occupancyClient;
    @MockitoBean private SecurityMlClient securityClient;
    @MockitoBean private CostMlClient costClient;
    @MockitoBean private JavaMailSender javaMailSender;

    private UUID facilityId;

    @BeforeEach
    void setup() {
        recommendationRepository.deleteAll();
        logRepository.deleteAll();
        alertRepository.deleteAll();
        costRepository.deleteAll();
        securityRepository.deleteAll();
        occupancyRepository.deleteAll();
        maintenanceRepository.deleteAll();
        energyRepository.deleteAll();
        assetRepository.deleteAll();
        facilityRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User(UUID.randomUUID(), "admin", "admin@test.local", passwordEncoder.encode("Password@123"), "Admin", Role.ADMIN));
        Facility f = facilityRepository.save(new Facility(
                UUID.randomUUID(), "TOWER-INT", "Central Intelligence Tower", "OFFICE_TOWER",
                "Bengaluru", "EC Phase 1", 150000.0, 8, 900, "ACTIVE"
        ));
        facilityId = f.getId();
        Asset chiller = assetRepository.save(new Asset(
                UUID.randomUUID(), f, "CHILLER-INT-1", "Chiller 1", "HVAC_CHILLER",
                "Plant", "Trane", 210.0, "OPERATIONAL", Instant.now()
        ));

        energyRepository.save(new EnergyUsage(UUID.randomUUID(), f, chiller, "Plant", Instant.now(), 260.0, 140.0, 275.0, 0.85, 31.0, 18.0, 200.0, true, "SYNTHETIC_IOT"));
        maintenanceRepository.save(new MaintenanceRecord(UUID.randomUUID(), f, chiller, Instant.now(), "PREDICTIVE", 7.8, 29.0, 38.0, 8.2, 1300, 65.0, 220, 5800.0, 42.0, 0.86, null, "CRITICAL", "Wear & thermal gradient", "SYNTHETIC_IOT"));
        occupancyRepository.save(new OccupancyRecord(UUID.randomUUID(), f, "Engineering Bay", Instant.now(), 210, 220, 95.5, 1180.0, 24.5, 51.0, 450.0, 208, "SYNTHETIC_IOT"));
        securityRepository.save(new SecurityEvent(UUID.randomUUID(), f, null, "Server Hall", Instant.now(), "UNKNOWN", "DOOR_FORCED", true, 35.0, 0.92, "CRITICAL", "Forced door", "SYNTHETIC_IOT"));
        costRepository.save(new CostReport(UUID.randomUUID(), f, LocalDate.now(), LocalDate.now(), "DAILY", 3200.0, 620.0, 90.0, 193.5, 850.0, 600.0, 2263.5, 290.0, "ON_PEAK", "SYNTHETIC_GENERATED"));
    }

    @Test
    void fullFiveAgentOrchestrationWithRetriesOverlapsAlertsAndEmail() throws Exception {
        String token = login("admin", "Password@123");

        // Energy succeeds after 1 transient failure (verifies retry policy!)
        AtomicInteger energyCalls = new AtomicInteger(0);
        when(energyClient.analyzeStrict(any())).thenAnswer(inv -> {
            if (energyCalls.incrementAndGet() == 1) {
                throw new RestClientException("Transient FastAPI timeout");
            }
            return new EnergyAnalyzeResp(
                    facilityId.toString(), "Plant", true, 0.88, true,
                    List.of("High HVAC load spike"), "ANOMALY", "NORMAL", 18.0, 76.9,
                    "HVAC 76.9% share", true, "HIGH", "1.0.0",
                    List.of(new EnergyRecItem(UUID.randomUUID().toString(), "HVAC_OPTIMIZATION", "HIGH", "Optimize Chiller", "Check condenser", 30.0, 0.0, 45.0))
            );
        });

        when(maintenanceClient.analyzeStrict(any())).thenReturn(new MaintAnalyzeResp(
                facilityId.toString(), "CHILLER-INT-1", "FAULT_RISK", "CRITICAL", 42.0,
                Map.of("final_rule_health_score", 42.0), "Rule method", 0.86, true, 0.775,
                List.of("High wear"), List.of("High tool wear"), "IMMEDIATE_WITHIN_24H", true, true,
                "hist_gradient_boosting_balanced", "1.0.0", "Estimate only",
                List.of(new MaintRecItem(UUID.randomUUID().toString(), facilityId.toString(), "CHILLER-INT-1", "URGENT", "IMMEDIATE_WITHIN_24H", "Service CHILLER-INT-1", "Urgent bearing service", true))
        ));

        when(occupancyClient.analyzeStrict(any())).thenReturn(new OccupancyAnalyzeResp(
                facilityId.toString(), "Engineering Bay", 95.5, 0.98, true, false, true,
                "OVERCROWDED", true, "CRITICAL", List.of("95.5% capacity & CO2 1180 ppm"),
                "Mitigate Overcrowding", "Redistribute seating and boost fresh air", "1.0.0"
        ));

        when(securityClient.analyzeStrict(any())).thenReturn(new SecurityAnalyzeResp(
                facilityId.toString(), "Server Hall", 0.92, true, "CRITICAL", true,
                List.of("DOOR_FORCED_OPEN"), "Lockdown Server Hall", "Dispatch patrol", "1.0.0"
        ));

        when(costClient.analyzeStrict(any())).thenReturn(new CostAnalyzeResp(
                facilityId.toString(), 1750.0, 2263.5, 1800.0, true, 463.5, 240.0,
                "CRITICAL", true, List.of("Budget overrun"), "Shift Peak Tariff Load", "Shift flexible load to off-peak", "1.0.0"
        ));

        mockMvc.perform(post("/api/v1/intelligence/orchestrate")
                        .header("Authorization", "Bearer " + token)
                        .param("facilityId", facilityId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.facilitiesEvaluated").value(1))
                .andExpect(jsonPath("$.data.facilityReports[0].overlappingIssues").isNotEmpty())
                .andExpect(jsonPath("$.data.facilityReports[0].alertsTriggered").value(6));

        // 5 agents logged + 5 domains + overlapping issue alert = 6 alerts
        assertThat(logRepository.count()).isEqualTo(5);
        assertThat(alertRepository.count()).isEqualTo(6);
        assertThat(recommendationRepository.count()).isEqualTo(5);
        verify(energyClient, times(2)).analyzeStrict(any());
        verify(javaMailSender, atLeast(1)).send(any(SimpleMailMessage.class));

        // Check status tracking endpoint
        mockMvc.perform(get("/api/v1/intelligence/status")
                        .header("Authorization", "Bearer " + token)
                        .param("facilityId", facilityId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statuses[0].status").value("COMPLETED"));
    }

    @Test
    void agentFailureHandledGracefullyWithoutStoppingRemainingAgents() throws Exception {
        String token = login("admin", "Password@123");

        when(energyClient.analyzeStrict(any())).thenThrow(new RestClientException("Energy ML service down"));
        when(maintenanceClient.analyzeStrict(any())).thenReturn(new MaintAnalyzeResp(
                facilityId.toString(), "CHILLER-INT-1", "HEALTHY", "LOW", 95.0,
                Map.of("final_rule_health_score", 95.0), "Rule", 0.05, false, 0.775,
                List.of(), List.of("Nominal"), "ROUTINE_30D", false, false, "hgb", "1.0.0", "Disclaimer", List.of()
        ));
        when(occupancyClient.analyzeStrict(any())).thenReturn(new OccupancyAnalyzeResp(
                facilityId.toString(), "Bay", 50.0, 0.9, false, false, false,
                "OPTIMAL", false, "LOW", List.of("Nominal"), "Nominal", "OK", "1.0.0"
        ));
        when(securityClient.analyzeStrict(any())).thenReturn(new SecurityAnalyzeResp(
                facilityId.toString(), "Lobby", 0.1, false, "LOW", false,
                List.of(), "Normal", "OK", "1.0.0"
        ));
        when(costClient.analyzeStrict(any())).thenReturn(new CostAnalyzeResp(
                facilityId.toString(), 1500.0, 1400.0, 1800.0, false, -400.0, 20.0,
                "LOW", false, List.of("On track"), "On track", "OK", "1.0.0"
        ));

        mockMvc.perform(post("/api/v1/intelligence/orchestrate")
                        .header("Authorization", "Bearer " + token)
                        .param("facilityId", facilityId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.facilityReports[0].agentStatuses[0].status").value("FAILED"));

        verify(energyClient, times(3)).analyzeStrict(any());
        assertThat(statusTracker.getForFacility(facilityId).get(0).status()).isEqualTo("FAILED");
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
