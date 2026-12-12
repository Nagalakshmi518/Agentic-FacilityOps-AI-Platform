package com.facilityops;

import com.facilityops.auth.Role;
import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.energy.EnergyMlClient;
import com.facilityops.energy.EnergyMlClient.*;
import com.facilityops.energy.EnergyUsageRepository;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.governance.AgentRecommendationRepository;
import com.facilityops.governance.AlertRepository;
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
class EnergyAgentIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private AssetRepository assetRepository;
    @Autowired private EnergyUsageRepository energyUsageRepository;
    @Autowired private AlertRepository alertRepository;
    @Autowired private AgentExecutionLogRepository logRepository;
    @Autowired private AgentRecommendationRepository recommendationRepository;

    @MockitoBean
    private EnergyMlClient energyMlClient;

    private UUID facilityId;
    private UUID assetId;

    @BeforeEach
    void setup() {
        recommendationRepository.deleteAll();
        logRepository.deleteAll();
        alertRepository.deleteAll();
        energyUsageRepository.deleteAll();
        assetRepository.deleteAll();
        facilityRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User(UUID.randomUUID(), "manager", "manager@test.local", passwordEncoder.encode("Password@123"), "Manager", Role.FACILITY_MANAGER));
        userRepository.save(new User(UUID.randomUUID(), "viewer", "viewer@test.local", passwordEncoder.encode("Password@123"), "Viewer", Role.VIEWER));

        Facility f = facilityRepository.save(new Facility(
                UUID.randomUUID(), "TOWER-T1", "Test Innovation Tower", "OFFICE_TOWER",
                "Bengaluru", "EC Phase 1", 120000.0, 6, 600, "ACTIVE"
        ));
        facilityId = f.getId();

        Asset a = assetRepository.save(new Asset(
                UUID.randomUUID(), f, "CHILLER-T1", "Test Chiller", "HVAC_CHILLER",
                "Central HVAC Plant", "Trane", 210.0, "OPERATIONAL", Instant.now()
        ));
        assetId = a.getId();
    }

    @Test
    void rbacAndEnergyAgentEndToEndPersistenceAndAlertGeneration() throws Exception {
        String viewerToken = login("viewer", "Password@123");
        String managerToken = login("manager", "Password@123");

        // VIEWER can read facilities, cannot post energy readings
        mockMvc.perform(get("/api/v1/facilities").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].code").value("TOWER-T1"));

        var reqDto = new com.facilityops.energy.EnergyService.CreateEnergyRequest(
                facilityId,
                assetId,
                "Central HVAC Plant",
                null,
                265.0,
                280.0,
                0.85,
                31.0,
                22.5,
                205.0,
                125.0,
                2,
                "SYNTHETIC_IOT"
        );
        String payload = objectMapper.writeValueAsString(reqDto);

        mockMvc.perform(post("/api/v1/energy")
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        when(energyMlClient.analyze(any())).thenReturn(Optional.of(new EnergyAnalyzeResp(
                facilityId.toString(),
                "Central HVAC Plant",
                true,
                0.89,
                true,
                List.of("IsolationForest flagged multivariate load deviation.", "Excessive HVAC share (77.4%)."),
                "ANOMALY",
                "EXCESS_WATER_FLOW",
                22.5,
                77.4,
                "High HVAC load share (77.4% of zone kWh).",
                true,
                "CRITICAL",
                "energy-anomaly-1.0.0",
                List.of(new EnergyRecItem(
                        UUID.randomUUID().toString(),
                        "HVAC_OPTIMIZATION",
                        "HIGH",
                        "Optimize Chiller Cooling Load",
                        "Inspect condenser water temperature and damper schedule.",
                        28.7,
                        0.0,
                        4.30
                ))
        )));

        when(energyMlClient.predict(any())).thenReturn(Optional.of(new EnergyPredictResp(
                facilityId.toString(),
                "Central HVAC Plant",
                148.6,
                125.0,
                14.2,
                0.566,
                "HistGradientBoostingRegressor",
                "energy-forecast-1.0.0"
        )));

        mockMvc.perform(post("/api/v1/energy")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reading.anomalyDetected").value(true))
                .andExpect(jsonPath("$.data.reading.predictedKwh").value(148.6))
                .andExpect(jsonPath("$.data.alertsTriggered").value(1));

        assertThat(energyUsageRepository.count()).isEqualTo(1);
        assertThat(alertRepository.count()).isEqualTo(1);
        assertThat(logRepository.count()).isEqualTo(1);
        assertThat(recommendationRepository.count()).isEqualTo(1);

        // Verify report & anomalies endpoints
        mockMvc.perform(get("/api/v1/energy/anomalies").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].consumptionKwh").value(265.0));

        mockMvc.perform(get("/api/v1/energy/report").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.anomaliesDetected").value(1))
                .andExpect(jsonPath("$.data.totalWaterM3").value(22.5));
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
