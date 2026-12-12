package com.facilityops;

import com.facilityops.auth.Role;
import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.cost.CostReport;
import com.facilityops.cost.CostReportRepository;
import com.facilityops.energy.EnergyUsage;
import com.facilityops.energy.EnergyUsageRepository;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.AgentExecutionLog;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.governance.AgentRecommendation;
import com.facilityops.governance.AgentRecommendationRepository;
import com.facilityops.governance.Alert;
import com.facilityops.governance.AlertRepository;
import com.facilityops.maintenance.MaintenanceRecord;
import com.facilityops.maintenance.MaintenanceRecordRepository;
import com.facilityops.maintenance.WorkOrder;
import com.facilityops.maintenance.WorkOrderRepository;
import com.facilityops.occupancy.OccupancyRecord;
import com.facilityops.occupancy.OccupancyRecordRepository;
import com.facilityops.securityevents.SecurityEvent;
import com.facilityops.securityevents.SecurityEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FacilityOpsFullE2ETest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private AssetRepository assetRepository;
    @Autowired private EnergyUsageRepository energyRepository;
    @Autowired private MaintenanceRecordRepository maintenanceRepository;
    @Autowired private WorkOrderRepository workOrderRepository;
    @Autowired private OccupancyRecordRepository occupancyRepository;
    @Autowired private SecurityEventRepository securityRepository;
    @Autowired private CostReportRepository costRepository;
    @Autowired private AlertRepository alertRepository;
    @Autowired private AgentExecutionLogRepository logRepository;
    @Autowired private AgentRecommendationRepository recommendationRepository;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private Facility facility;
    private Asset asset;
    private String adminToken;
    private String managerToken;
    private String viewerToken;

    @BeforeEach
    void setup() throws Exception {
        recommendationRepository.deleteAll();
        logRepository.deleteAll();
        workOrderRepository.deleteAll();
        alertRepository.deleteAll();
        costRepository.deleteAll();
        securityRepository.deleteAll();
        occupancyRepository.deleteAll();
        maintenanceRepository.deleteAll();
        energyRepository.deleteAll();
        assetRepository.deleteAll();
        facilityRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User(UUID.randomUUID(), "e2e_admin", "e2e_admin@facilityops.local",
                passwordEncoder.encode("Pass123!"), "E2E Admin", Role.ADMIN));
        userRepository.save(new User(UUID.randomUUID(), "e2e_manager", "e2e_manager@facilityops.local",
                passwordEncoder.encode("Pass123!"), "E2E Manager", Role.FACILITY_MANAGER));
        userRepository.save(new User(UUID.randomUUID(), "e2e_viewer", "e2e_viewer@facilityops.local",
                passwordEncoder.encode("Pass123!"), "E2E Viewer", Role.VIEWER));

        adminToken = login("e2e_admin", "Pass123!");
        managerToken = login("e2e_manager", "Pass123!");
        viewerToken = login("e2e_viewer", "Pass123!");

        facility = facilityRepository.save(new Facility(
                UUID.randomUUID(), "E2E-T1", "E2E Innovation Tower", "OFFICE_TOWER",
                "Bengaluru", "Campus Block A", 120000.0, 6, 800, "ACTIVE"
        ));
        asset = assetRepository.save(new Asset(
                UUID.randomUUID(), facility, "CHILLER-E2E", "Centrifugal Chiller E2E",
                "HVAC_CHILLER", "Central Plant", "Trane", 200.0, "OPERATIONAL", Instant.now()
        ));

        Instant ts = LocalDate.now(ZoneOffset.UTC).atTime(12, 0).toInstant(ZoneOffset.UTC);
        LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
        energyRepository.save(new EnergyUsage(
                UUID.randomUUID(), facility, asset, "Central Plant", ts,
                150.0, 145.0, 165.0, 0.94, 29.0, 22.5, 98.0, false, "SYNTHETIC_IOT"
        ));
        energyRepository.save(new EnergyUsage(
                UUID.randomUUID(), facility, asset, "Central Plant", ts.plusSeconds(3600),
                260.0, 150.0, 275.0, 0.88, 30.0, 31.5, 190.0, true, "SYNTHETIC_IOT"
        ));
        maintenanceRepository.save(new MaintenanceRecord(
                UUID.randomUUID(), facility, asset, ts, "PREDICTIVE",
                7.1, 28.0, 62.0, 8.4, 1420, 48.0, 180,
                5400.0, 62.0, 0.72, 220.0, "HIGH", "Bearing vibration elevated", "SYNTHETIC_IOT"
        ));
        occupancyRepository.save(new OccupancyRecord(
                UUID.randomUUID(), facility, "Floor 3 Wing", ts,
                160, 200, 80.0, 880.0, 23.1, 47.0, 440.0, 155, "SYNTHETIC_IOT"
        ));
        securityRepository.save(new SecurityEvent(
                UUID.randomUUID(), facility, asset, "Server Hall A", ts,
                "UNKNOWN", "DOOR_FORCED", true, 32.0, 0.91, "CRITICAL", "Forced entry test", "SYNTHETIC_IOT"
        ));
        costRepository.save(new CostReport(
                UUID.randomUUID(), facility, todayUtc, todayUtc,
                "DAILY", 410.0, 615.0, 54.0, 110.0, 340.0, 280.0, 1345.0, 185.0, "ON_PEAK", "SYNTHETIC_GENERATED"
        ));
        Alert alert = alertRepository.save(new Alert(
                UUID.randomUUID(), facility, asset, "ENERGY", "HIGH", "OPEN",
                "High HVAC Draw", "Chiller draw exceeded baseline.", ts
        ));
        workOrderRepository.save(new WorkOrder(
                UUID.randomUUID(), facility, asset, alert, "WO-E2E-1",
                "Inspect Chiller", "Inspect condenser & bearing", "HIGH", "OPEN",
                "AGENT_PREDICTION", 420.0, ts.plusSeconds(86400)
        ));
        AgentExecutionLog log = logRepository.save(new AgentExecutionLog(
                UUID.randomUUID(), facility, null, "INTELLIGENCE_ENGINE", "COMPLETED",
                "e2e-corr-1", 6, 1, 1, 120L, "Seeded intelligence summary", null
        ));
        recommendationRepository.save(new AgentRecommendation(
                UUID.randomUUID(), log, facility, asset, "COST_AGENT", "PEAK_SHAVING",
                "HIGH", "PENDING", "Pre-cool off peak", "Shift cooling load before 14:00", 185.0, 0.89
        ));
    }

    private String login(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    @Test
    void authenticationAndRbacEnforcementWorkAcrossRoles() throws Exception {
        // Invalid credentials rejected
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "e2e_admin", "password", "wrong"))))
                .andExpect(status().isUnauthorized());

        // Missing token rejected
        mockMvc.perform(get("/api/v1/facilities"))
                .andExpect(status().isForbidden());

        // Authenticated /auth/me works
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("e2e_viewer"))
                .andExpect(jsonPath("$.data.role").value("VIEWER"));

        // VIEWER can read, cannot mutate facilities or read user directory
        mockMvc.perform(get("/api/v1/facilities").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1));

        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/facilities")
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "BLK-V", "name", "Blocked", "facilityType", "OFFICE_TOWER",
                                "city", "Pune", "address", "Street 1", "totalAreaSqft", 10000, "floors", 2, "maxOccupancy", 100
                        ))))
                .andExpect(status().isForbidden());

        // FACILITY_MANAGER can create alerts & facilities, cannot list ADMIN users
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/facilities")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "MGR-T2", "name", "Manager Tower", "facilityType", "OFFICE_TOWER",
                                "city", "Pune", "address", "Street 2", "totalAreaSqft", 25000, "floors", 3, "maxOccupancy", 200
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("MGR-T2"));

        // ADMIN can list users
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void domainApisAlertLifecycleDashboardSummaryAndReportsWorkEndToEnd() throws Exception {
        // Verify domain endpoints return persisted PostgreSQL/JPA records
        mockMvc.perform(get("/api/v1/assets").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].assetTag").value("CHILLER-E2E"));
        mockMvc.perform(get("/api/v1/occupancy").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].utilizationPct").value(80.0));
        mockMvc.perform(get("/api/v1/security").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].eventType").value("DOOR_FORCED"));
        mockMvc.perform(get("/api/v1/cost").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].totalCostUsd").value(1345.0));

        // Alert lifecycle: create -> acknowledge -> resolve
        MvcResult alertCreateRes = mockMvc.perform(post("/api/v1/alerts")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "facilityId", facility.getId(),
                                "assetId", asset.getId(),
                                "sourceAgent", "OCCUPANCY",
                                "severity", "MEDIUM",
                                "title", "Overcrowding Alert",
                                "message", "Zone density above 85%"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn();
        String alertId = objectMapper.readTree(alertCreateRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(patch("/api/v1/alerts/" + alertId + "/acknowledge")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACKNOWLEDGED"));

        mockMvc.perform(patch("/api/v1/alerts/" + alertId + "/resolve")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        // Dashboard summary calculations check
        mockMvc.perform(get("/api/v1/reports/facility-summary").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalFacilities").value(1))
                .andExpect(jsonPath("$.data.totalAssets").value(1))
                .andExpect(jsonPath("$.data.energyReadingsCount").value(2))
                .andExpect(jsonPath("$.data.totalElectricityKwh").value(410.0))
                .andExpect(jsonPath("$.data.totalWaterM3").value(54.0))
                .andExpect(jsonPath("$.data.energyAnomaliesDetected").value(1))
                .andExpect(jsonPath("$.data.openAlertsCount").value(1))
                .andExpect(jsonPath("$.data.workOrdersCount").value(1));

        // Test all 6 domain report types + CSV + PDF exports within matching date window
        String startStr = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString();
        String endStr = LocalDate.now(ZoneOffset.UTC).plusDays(1).toString();
        for (String reportType : List.of("ENERGY", "MAINTENANCE", "OCCUPANCY", "SECURITY", "COST", "INTELLIGENCE")) {
            mockMvc.perform(get("/api/v1/reports/domain")
                            .param("reportType", reportType)
                            .param("facilityId", facility.getId().toString())
                            .param("startDate", startStr)
                            .param("endDate", endStr)
                            .header("Authorization", "Bearer " + viewerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.reportType").value(reportType))
                    .andExpect(jsonPath("$.data.recordCount").value(org.hamcrest.Matchers.greaterThan(0)));

            MvcResult csvRes = mockMvc.perform(get("/api/v1/reports/export/csv")
                            .param("reportType", reportType)
                            .param("startDate", startStr)
                            .param("endDate", endStr)
                            .header("Authorization", "Bearer " + viewerToken))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/csv")))
                    .andReturn();
            assertThat(csvRes.getResponse().getContentAsString()).contains("\n");

            MvcResult pdfRes = mockMvc.perform(get("/api/v1/reports/export/pdf")
                            .param("reportType", reportType)
                            .param("startDate", startStr)
                            .param("endDate", endStr)
                            .header("Authorization", "Bearer " + viewerToken))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/pdf"))
                    .andReturn();
            byte[] pdfBytes = pdfRes.getResponse().getContentAsByteArray();
            String pdfText = new String(pdfBytes, StandardCharsets.US_ASCII);
            assertThat(pdfText).startsWith("%PDF-1.4");
            assertThat(pdfText).contains("%%EOF");
        }

        // Date range outside seeded timestamps returns 0 rows cleanly
        mockMvc.perform(get("/api/v1/reports/domain")
                        .param("reportType", "ENERGY")
                        .param("startDate", "2027-01-01")
                        .param("endDate", "2027-01-31")
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recordCount").value(0));
    }
}
