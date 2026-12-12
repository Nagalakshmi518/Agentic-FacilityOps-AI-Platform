package com.facilityops.intelligence;

import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.cost.CostMlClient;
import com.facilityops.cost.CostMlClient.*;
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
import com.facilityops.governance.AgentExecutionLog;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.intelligence.AgentResultService.AgentOutcome;
import com.facilityops.intelligence.AgentResultService.FacilityIntelligenceBundle;
import com.facilityops.maintenance.MaintenanceMlClient;
import com.facilityops.maintenance.MaintenanceMlClient.*;
import com.facilityops.maintenance.MaintenanceRecord;
import com.facilityops.maintenance.MaintenanceRecordRepository;
import com.facilityops.occupancy.OccupancyMlClient;
import com.facilityops.occupancy.OccupancyMlClient.*;
import com.facilityops.occupancy.OccupancyRecord;
import com.facilityops.occupancy.OccupancyRecordRepository;
import com.facilityops.securityevents.SecurityEvent;
import com.facilityops.securityevents.SecurityEventRepository;
import com.facilityops.securityevents.SecurityMlClient;
import com.facilityops.securityevents.SecurityMlClient.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.function.Supplier;

@Service
@Transactional
public class AgentExecutionService {
    private static final Logger log = LoggerFactory.getLogger(AgentExecutionService.class);

    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;
    private final EnergyUsageRepository energyRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final OccupancyRecordRepository occupancyRepository;
    private final SecurityEventRepository securityRepository;
    private final CostReportRepository costRepository;
    private final UserRepository userRepository;
    private final AgentExecutionLogRepository logRepository;

    private final EnergyMlClient energyClient;
    private final MaintenanceMlClient maintenanceClient;
    private final OccupancyMlClient occupancyClient;
    private final SecurityMlClient securityClient;
    private final CostMlClient costClient;

    private final RetryExecutor retryExecutor;
    private final AgentStatusTracker statusTracker;
    private final AgentResultService resultService;

    private final boolean scheduleEnabled;
    private final int maxAttempts;
    private final long backoffMs;
    private final double defaultBudgetThresholdUsd;

    public AgentExecutionService(
            FacilityRepository facilityRepository,
            AssetRepository assetRepository,
            EnergyUsageRepository energyRepository,
            MaintenanceRecordRepository maintenanceRepository,
            OccupancyRecordRepository occupancyRepository,
            SecurityEventRepository securityRepository,
            CostReportRepository costRepository,
            UserRepository userRepository,
            AgentExecutionLogRepository logRepository,
            EnergyMlClient energyClient,
            MaintenanceMlClient maintenanceClient,
            OccupancyMlClient occupancyClient,
            SecurityMlClient securityClient,
            CostMlClient costClient,
            RetryExecutor retryExecutor,
            AgentStatusTracker statusTracker,
            AgentResultService resultService,
            @Value("${app.intelligence.schedule-enabled:false}") boolean scheduleEnabled,
            @Value("${app.intelligence.retry-max-attempts:3}") int maxAttempts,
            @Value("${app.intelligence.retry-backoff-ms:150}") long backoffMs,
            @Value("${app.intelligence.default-budget-threshold-usd:1800.0}") double defaultBudgetThresholdUsd) {
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
        this.energyRepository = energyRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.occupancyRepository = occupancyRepository;
        this.securityRepository = securityRepository;
        this.costRepository = costRepository;
        this.userRepository = userRepository;
        this.logRepository = logRepository;
        this.energyClient = energyClient;
        this.maintenanceClient = maintenanceClient;
        this.occupancyClient = occupancyClient;
        this.securityClient = securityClient;
        this.costClient = costClient;
        this.retryExecutor = retryExecutor;
        this.statusTracker = statusTracker;
        this.resultService = resultService;
        this.scheduleEnabled = scheduleEnabled;
        this.maxAttempts = maxAttempts;
        this.backoffMs = backoffMs;
        this.defaultBudgetThresholdUsd = defaultBudgetThresholdUsd;
    }

    @Scheduled(fixedDelayString = "${app.intelligence.schedule-interval-ms:60000}", initialDelay = 15000)
    public void scheduledOrchestration() {
        if (scheduleEnabled) {
            log.info("Running scheduled 5-agent Facility Intelligence cycle...");
            orchestrateAll(null, "system-scheduler");
        }
    }

    public Map<String, Object> orchestrateAll(UUID targetFacilityId, String username) {
        List<Facility> facilities = targetFacilityId != null
                ? List.of(facilityRepository.findById(targetFacilityId)
                        .orElseThrow(() -> new IllegalArgumentException("Facility not found: " + targetFacilityId)))
                : facilityRepository.findAll();

        User triggeredBy = username != null ? userRepository.findByUsername(username).orElse(null) : null;
        String corrId = Optional.ofNullable(MDC.get("correlationId")).orElse(UUID.randomUUID().toString().substring(0, 8));

        List<Map<String, Object>> facilityReports = new ArrayList<>();
        for (Facility facility : facilities) {
            facilityReports.add(orchestrateFacility(facility, triggeredBy, corrId));
        }

        double avgHealth = facilityReports.stream()
                .mapToDouble(r -> ((Number) r.get("facilityHealthScore")).doubleValue())
                .average().orElse(100.0);

        return Map.of(
                "orchestratedAt", Instant.now(),
                "correlationId", corrId,
                "facilitiesEvaluated", facilityReports.size(),
                "averageFacilityHealthScore", Math.round(avgHealth * 10.0) / 10.0,
                "facilityReports", facilityReports
        );
    }

    private Map<String, Object> orchestrateFacility(Facility facility, User triggeredBy, String corrId) {
        Map<String, AgentExecutionLog> execLogs = new LinkedHashMap<>();

        // Fetch latest domain telemetry from PostgreSQL for all 5 agents
        List<EnergyUsage> energies = energyRepository.findByFacilityIdOrderByRecordedAtDesc(facility.getId(), PageRequest.of(0, 3));
        List<MaintenanceRecord> maints = maintenanceRepository.findAll(
                (r, q, cb) -> cb.equal(r.get("facility").get("id"), facility.getId()),
                PageRequest.of(0, 1, Sort.by("recordedAt").descending())).getContent();
        List<OccupancyRecord> occs = occupancyRepository.findAll(
                (r, q, cb) -> cb.equal(r.get("facility").get("id"), facility.getId()),
                PageRequest.of(0, 1, Sort.by("recordedAt").descending())).getContent();
        List<SecurityEvent> secs = securityRepository.findAll(
                (r, q, cb) -> cb.equal(r.get("facility").get("id"), facility.getId()),
                PageRequest.of(0, 5, Sort.by("eventTime").descending())).getContent();
        List<CostReport> costs = costRepository.findAll(
                (r, q, cb) -> cb.equal(r.get("facility").get("id"), facility.getId()),
                PageRequest.of(0, 1, Sort.by("reportPeriodStart").descending())).getContent();

        // 1. Energy Agent (real REST API call with retry & failure tracking)
        AgentOutcome<EnergyAnalyzeResp> energyOut = runAgent(facility, triggeredBy, corrId, "ENERGY_AGENT", energies.size(), execLogs, () -> {
            EnergyUsage latest = energies.isEmpty() ? null : energies.get(0);
            double kwh = latest != null ? latest.getConsumptionKwh() : 45.0;
            double avg = energies.isEmpty() ? kwh : energies.stream().mapToDouble(EnergyUsage::getConsumptionKwh).average().orElse(kwh);
            ZonedDateTime zdt = (latest != null ? latest.getRecordedAt() : Instant.now()).atZone(ZoneOffset.UTC);
            return energyClient.analyzeStrict(new EnergyAnalyzeReq(
                    facility.getId().toString(),
                    latest != null ? latest.getZoneName() : "Main Zone",
                    zdt.toInstant().toString(),
                    kwh,
                    latest != null && latest.getPredictedKwh() != null ? latest.getPredictedKwh() : avg,
                    avg, avg, 0.18, 235.0,
                    latest != null && latest.getPowerFactor() != null ? latest.getPowerFactor() : 0.94,
                    latest != null ? latest.getHvacKwh() : null,
                    latest != null ? latest.getWaterM3() : 5.0,
                    12.0,
                    zdt.getHour(),
                    occs.isEmpty() ? 25 : occs.get(0).getOccupiedCount(),
                    latest != null ? latest.getDataSource() : "SYNTHETIC_IOT"
            ));
        });

        // 2. Maintenance Agent
        AgentOutcome<MaintAnalyzeResp> maintOut = runAgent(facility, triggeredBy, corrId, "MAINTENANCE_AGENT", maints.size(), execLogs, () -> {
            MaintenanceRecord latest = maints.isEmpty() ? null : maints.get(0);
            List<Asset> assets = assetRepository.findByFacilityId(facility.getId());
            Asset targetAsset = latest != null ? latest.getAsset() : (assets.isEmpty() ? null : assets.get(0));
            return maintenanceClient.analyzeStrict(new MaintAnalyzeReq(
                    targetAsset != null ? targetAsset.getId().toString() : facility.getId().toString(),
                    targetAsset != null ? targetAsset.getAssetTag() : "ASSET-01",
                    targetAsset != null ? targetAsset.getAssetType() : "HVAC_CHILLER",
                    1,
                    latest != null && latest.getAirTempC() != null ? latest.getAirTempC() : 25.0,
                    latest != null ? latest.getTemperatureC() : 36.0,
                    latest != null && latest.getRotationalSpeedRpm() != null ? latest.getRotationalSpeedRpm() : 1500,
                    latest != null && latest.getTorqueNm() != null ? latest.getTorqueNm() : 40.0,
                    latest != null && latest.getToolWearMin() != null ? latest.getToolWearMin() : 50,
                    latest != null ? latest.getRuntimeHours() : 2500.0
            ));
        });

        // 3. Occupancy Agent
        AgentOutcome<OccupancyAnalyzeResp> occOut = runAgent(facility, triggeredBy, corrId, "OCCUPANCY_AGENT", occs.size(), execLogs, () -> {
            OccupancyRecord latest = occs.isEmpty() ? null : occs.get(0);
            ZonedDateTime zdt = (latest != null ? latest.getRecordedAt() : Instant.now()).atZone(ZoneOffset.UTC);
            return occupancyClient.analyzeStrict(new OccupancyAnalyzeReq(
                    facility.getId().toString(),
                    latest != null ? latest.getZoneName() : "Main Bay",
                    latest != null ? latest.getOccupiedCount() : 40,
                    latest != null ? latest.getCapacity() : facility.getMaxOccupancy(),
                    latest != null && latest.getTemperatureC() != null ? latest.getTemperatureC() : 22.5,
                    latest != null && latest.getHumidityPct() != null ? latest.getHumidityPct() : 46.0,
                    latest != null && latest.getLightLux() != null ? latest.getLightLux() : 420.0,
                    latest != null && latest.getCo2Ppm() != null ? latest.getCo2Ppm() : 620.0,
                    zdt.getHour(),
                    zdt.getDayOfWeek().getValue() - 1,
                    zdt.getDayOfWeek().getValue() >= 6
            ));
        });

        // 4. Security Agent
        AgentOutcome<SecurityAnalyzeResp> secOut = runAgent(facility, triggeredBy, corrId, "SECURITY_AGENT", secs.size(), execLogs, () -> {
            SecurityEvent latest = secs.isEmpty() ? null : secs.get(0);
            long failed = secs.stream().filter(s -> "ENTRY_DENIED".equals(s.getEventType())).count();
            boolean forced = secs.stream().anyMatch(s -> "DOOR_FORCED".equals(s.getEventType()));
            ZonedDateTime zdt = (latest != null ? latest.getEventTime() : Instant.now()).atZone(ZoneOffset.UTC);
            return securityClient.analyzeStrict(new SecurityAnalyzeReq(
                    facility.getId().toString(),
                    latest != null ? latest.getZoneName() : "Main Lobby",
                    forced ? 5 : 2,
                    zdt.getHour(),
                    zdt.getDayOfWeek().getValue() - 1,
                    latest != null && latest.isAfterHours(),
                    (int) failed,
                    latest != null ? latest.getDoorHeldSeconds() : 4.0,
                    forced,
                    secs.size()
            ));
        });

        // 5. Cost Optimization Agent
        AgentOutcome<CostAnalyzeResp> costOut = runAgent(facility, triggeredBy, corrId, "COST_AGENT", costs.size(), execLogs, () -> {
            CostReport latest = costs.isEmpty() ? null : costs.get(0);
            double occRate = occs.isEmpty() ? 45.0 : occs.get(0).getUtilizationPct();
            return costClient.analyzeStrict(new CostAnalyzeReq(
                    facility.getId().toString(),
                    0,
                    ZonedDateTime.now(ZoneOffset.UTC).getDayOfWeek().getValue() - 1,
                    false,
                    Math.min(100.0, occRate),
                    latest != null ? latest.getTariffTier() : "MID_PEAK",
                    0.135,
                    latest != null ? latest.getElectricityKwh() : 1500.0,
                    latest != null ? latest.getWaterM3() : 40.0,
                    latest != null ? latest.getTotalCostUsd() : 1200.0,
                    defaultBudgetThresholdUsd
            ));
        });

        FacilityIntelligenceBundle bundle = new FacilityIntelligenceBundle(
                facility, energyOut, maintOut, occOut, secOut, costOut
        );
        Map<String, Object> report = new LinkedHashMap<>(resultService.aggregateAndPersist(bundle, execLogs));
        report.put("agentStatuses", statusTracker.getForFacility(facility.getId()));
        return report;
    }

    private <T> AgentOutcome<T> runAgent(
            Facility facility,
            User triggeredBy,
            String corrId,
            String agentName,
            int inputCount,
            Map<String, AgentExecutionLog> execLogs,
            Supplier<T> call) {
        long start = System.currentTimeMillis();
        statusTracker.update(facility.getId(), agentName, "RUNNING", 1, 0L, null);
        try {
            RetryExecutor.RetryResult<T> result = retryExecutor.execute(
                    agentName + "@" + facility.getCode(),
                    maxAttempts,
                    backoffMs,
                    attempt -> statusTracker.update(facility.getId(), agentName, "RETRYING", attempt + 1, System.currentTimeMillis() - start, "Retrying transient failure"),
                    call
            );
            long dur = System.currentTimeMillis() - start;
            statusTracker.update(facility.getId(), agentName, "COMPLETED", result.attemptsUsed(), dur, null);
            AgentExecutionLog entry = logRepository.save(new AgentExecutionLog(
                    UUID.randomUUID(), facility, triggeredBy, agentName, "COMPLETED", corrId,
                    inputCount, 1, 0, dur, agentName + " completed via live REST API in " + result.attemptsUsed() + " attempt(s).", null
            ));
            execLogs.put(agentName, entry);
            return new AgentOutcome<>(agentName, true, result.value(), null, result.attemptsUsed(), dur);
        } catch (RuntimeException ex) {
            long dur = System.currentTimeMillis() - start;
            statusTracker.update(facility.getId(), agentName, "FAILED", maxAttempts, dur, ex.getMessage());
            AgentExecutionLog entry = logRepository.save(new AgentExecutionLog(
                    UUID.randomUUID(), facility, triggeredBy, agentName, "FAILED", corrId,
                    inputCount, 0, 0, dur, agentName + " failed after " + maxAttempts + " attempt(s).", ex.getMessage()
            ));
            execLogs.put(agentName, entry);
            log.error("{} failed for facility {} after {} attempts: {}", agentName, facility.getCode(), maxAttempts, ex.getMessage());
            return new AgentOutcome<>(agentName, false, null, ex.getMessage(), maxAttempts, dur);
        }
    }
}
