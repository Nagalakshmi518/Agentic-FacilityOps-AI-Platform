package com.facilityops.maintenance;

import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.*;
import com.facilityops.maintenance.MaintenanceMlClient.*;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional
public class MaintenanceService {

    public record MaintenanceDto(
            UUID id, UUID facilityId, String facilityName, UUID assetId, String assetTag, Instant recordedAt,
            String maintenanceType, double vibrationMmS, Double airTempC, double temperatureC, Double pressureBar,
            Integer rotationalSpeedRpm, Double torqueNm, Integer toolWearMin, double runtimeHours,
            Double ruleHealthScore, Double failureProbability, Double estimatedRulHours, String riskLevel,
            String notes, String dataSource
    ) {
        public static MaintenanceDto from(MaintenanceRecord m) {
            return new MaintenanceDto(
                    m.getId(), m.getFacility().getId(), m.getFacility().getName(),
                    m.getAsset().getId(), m.getAsset().getAssetTag(), m.getRecordedAt(),
                    m.getMaintenanceType(), m.getVibrationMmS(), m.getAirTempC(), m.getTemperatureC(),
                    m.getPressureBar(), m.getRotationalSpeedRpm(), m.getTorqueNm(), m.getToolWearMin(),
                    m.getRuntimeHours(), m.getRuleHealthScore(), m.getFailureProbability(),
                    m.getEstimatedRulHours(), m.getRiskLevel(), m.getNotes(), m.getDataSource()
            );
        }
    }

    public record CreateMaintenanceRequest(
            UUID facilityId,
            UUID assetId,
            String maintenanceType,
            double vibrationMmS,
            Double airTempC,
            double temperatureC,
            Double pressureBar,
            Integer rotationalSpeedRpm,
            Double torqueNm,
            Integer toolWearMin,
            double runtimeHours,
            Integer productQualityTier,
            String notes,
            String dataSource
    ) {}

    public record WorkOrderDto(
            UUID id, UUID facilityId, UUID assetId, String assetTag, String workOrderNumber,
            String title, String description, String priority, String status, String source,
            Double estimatedCostUsd, Instant dueDate, Instant completedAt
    ) {
        public static WorkOrderDto from(WorkOrder w) {
            return new WorkOrderDto(
                    w.getId(), w.getFacility().getId(), w.getAsset().getId(), w.getAsset().getAssetTag(),
                    w.getWorkOrderNumber(), w.getTitle(), w.getDescription(), w.getPriority(), w.getStatus(),
                    w.getSource(), w.getEstimatedCostUsd(), w.getDueDate(), w.getCompletedAt()
            );
        }
    }

    private final MaintenanceRecordRepository maintenanceRepository;
    private final WorkOrderRepository workOrderRepository;
    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final MaintenanceMlClient mlClient;
    private final AgentExecutionLogRepository logRepository;
    private final AgentRecommendationRepository recommendationRepository;
    private final AlertService alertService;

    public MaintenanceService(
            MaintenanceRecordRepository maintenanceRepository,
            WorkOrderRepository workOrderRepository,
            FacilityRepository facilityRepository,
            AssetRepository assetRepository,
            UserRepository userRepository,
            MaintenanceMlClient mlClient,
            AgentExecutionLogRepository logRepository,
            AgentRecommendationRepository recommendationRepository,
            AlertService alertService) {
        this.maintenanceRepository = maintenanceRepository;
        this.workOrderRepository = workOrderRepository;
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
        this.mlClient = mlClient;
        this.logRepository = logRepository;
        this.recommendationRepository = recommendationRepository;
        this.alertService = alertService;
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceDto> listMaintenance(UUID facilityId, String riskLevel, Pageable pageable) {
        Specification<MaintenanceRecord> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (riskLevel != null && !riskLevel.isBlank()) p.add(cb.equal(root.get("riskLevel"), riskLevel.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.from(maintenanceRepository.findAll(spec, pageable), MaintenanceDto::from);
    }

    public Map<String, Object> createAndAnalyze(CreateMaintenanceRequest req, String username) {
        long startMs = System.currentTimeMillis();
        Facility facility = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        Asset asset = assetRepository.findById(req.assetId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "Asset not found"));
        User user = username != null ? userRepository.findByUsername(username).orElse(null) : null;

        double airTemp = req.airTempC() != null ? req.airTempC() : 25.0;
        int rpm = req.rotationalSpeedRpm() != null ? req.rotationalSpeedRpm() : 1500;
        double torque = req.torqueNm() != null ? req.torqueNm() : 40.0;
        int wear = req.toolWearMin() != null ? req.toolWearMin() : 50;
        int quality = req.productQualityTier() != null ? req.productQualityTier() : 1;

        MaintAnalyzeReq mlReq = new MaintAnalyzeReq(
                asset.getId().toString(),
                asset.getAssetTag(),
                asset.getAssetType(),
                quality,
                airTemp,
                req.temperatureC(),
                rpm,
                torque,
                wear,
                req.runtimeHours()
        );

        MaintAnalyzeResp analysis = mlClient.analyze(mlReq)
                .orElseGet(() -> fallbackAnalysis(asset, wear, torque, req.temperatureC(), airTemp));

        // Update asset lifecycle status based on evaluated condition
        String newAssetStatus = switch (analysis.riskLevel()) {
            case "CRITICAL" -> "FAULT";
            case "HIGH", "MEDIUM" -> "WARNING";
            default -> "OPERATIONAL";
        };
        asset.setStatus(newAssetStatus);
        assetRepository.save(asset);

        MaintenanceRecord saved = maintenanceRepository.save(new MaintenanceRecord(
                UUID.randomUUID(),
                facility,
                asset,
                Instant.now(),
                req.maintenanceType() != null ? req.maintenanceType().toUpperCase() : "PREDICTIVE",
                req.vibrationMmS(),
                airTemp,
                req.temperatureC(),
                req.pressureBar(),
                rpm,
                torque,
                wear,
                req.runtimeHours(),
                analysis.ruleHealthScore(),
                analysis.mlFailureProbability(),
                null,
                analysis.riskLevel(),
                req.notes() != null && !req.notes().isBlank() ? req.notes() : String.join("; ", analysis.explainableReasons()),
                req.dataSource() != null ? req.dataSource() : "SYNTHETIC_IOT"
        ));

        int alertsTriggered = 0;
        Alert raisedAlert = null;
        if (analysis.alertRecommended()) {
            String msg = String.format("Rule Health Score: %.1f/100 | ML Failure-Risk Prob: %.1f%%. Reasons: %s",
                    analysis.ruleHealthScore(),
                    analysis.mlFailureProbability() * 100.0,
                    String.join("; ", analysis.explainableReasons()));
            var opt = alertService.raiseAgentAlert(
                    facility,
                    asset,
                    "MAINTENANCE",
                    "CRITICAL".equals(analysis.riskLevel()) ? "CRITICAL" : "HIGH",
                    "Predictive Maintenance Risk on " + asset.getAssetTag(),
                    msg
            );
            if (opt.isPresent()) {
                raisedAlert = opt.get();
                alertsTriggered++;
            }
        }

        WorkOrder createdWo = null;
        if (analysis.workOrderRecommended()
                && !workOrderRepository.existsByAssetIdAndStatusIn(asset.getId(), List.of("OPEN", "IN_PROGRESS"))) {
            String woNum = "WO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            int dueDays = "CRITICAL".equals(analysis.riskLevel()) ? 1 : 3;
            createdWo = workOrderRepository.save(new WorkOrder(
                    UUID.randomUUID(),
                    facility,
                    asset,
                    raisedAlert,
                    woNum,
                    "Inspect & Service " + asset.getAssetTag() + " (" + analysis.riskLevel() + " Risk)",
                    String.join("; ", analysis.explainableReasons()) + ". " + analysis.disclaimer(),
                    "CRITICAL".equals(analysis.riskLevel()) ? "URGENT" : "HIGH",
                    "OPEN",
                    "AGENT_PREDICTION",
                    "CRITICAL".equals(analysis.riskLevel()) ? 850.0 : 450.0,
                    Instant.now().plus(dueDays, ChronoUnit.DAYS)
            ));
        }

        String corrId = Optional.ofNullable(MDC.get("correlationId")).orElse(UUID.randomUUID().toString().substring(0, 8));
        AgentExecutionLog execLog = logRepository.save(new AgentExecutionLog(
                UUID.randomUUID(),
                facility,
                user,
                "MAINTENANCE_AGENT",
                "COMPLETED",
                corrId,
                1,
                analysis.recommendations().size(),
                alertsTriggered,
                System.currentTimeMillis() - startMs,
                String.format("%s evaluated (%s): ruleHealth=%.1f, mlRisk=%.2f%%",
                        asset.getAssetTag(), analysis.riskLevel(), analysis.ruleHealthScore(), analysis.mlFailureProbability() * 100.0),
                null
        ));

        for (MaintRecItem rec : analysis.recommendations()) {
            recommendationRepository.save(new AgentRecommendation(
                    UUID.randomUUID(),
                    execLog,
                    facility,
                    asset,
                    "MAINTENANCE_AGENT",
                    rec.scheduleWindow(),
                    "URGENT".equals(rec.priority()) ? "CRITICAL" : rec.priority(),
                    "PENDING",
                    rec.title(),
                    rec.description(),
                    0.0,
                    1.0 - analysis.mlFailureProbability() * 0.2
            ));
        }

        return Map.of(
                "record", MaintenanceDto.from(saved),
                "analysis", analysis,
                "workOrderCreated", createdWo != null ? WorkOrderDto.from(createdWo) : Map.of(),
                "alertsTriggered", alertsTriggered
        );
    }

    public MaintPredictResp predictOnly(MaintAnalyzeReq req) {
        return mlClient.predict(req).orElse(new MaintPredictResp(
                req.equipmentId(),
                0.1,
                false,
                0.775,
                "LOW",
                List.of("Fallback prediction (ML service offline)."),
                "FallbackRule",
                "fallback-1.0",
                "Failure risk is probabilistic and does not guarantee actual equipment failure."
        ));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getEquipmentHealthOverview(UUID facilityId) {
        List<Asset> assets = facilityId != null ? assetRepository.findByFacilityId(facilityId) : assetRepository.findAll();
        return assets.stream().map(a -> {
            List<MaintenanceRecord> recs = maintenanceRepository.findAll(
                    (root, q, cb) -> cb.equal(root.get("asset").get("id"), a.getId()),
                    PageRequest.of(0, 1, org.springframework.data.domain.Sort.by("recordedAt").descending())
            ).getContent();
            MaintenanceRecord latest = recs.isEmpty() ? null : recs.get(0);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("assetId", a.getId());
            item.put("assetTag", a.getAssetTag());
            item.put("name", a.getName());
            item.put("assetType", a.getAssetType());
            item.put("assetStatus", a.getStatus());
            item.put("ruleHealthScore", latest != null && latest.getRuleHealthScore() != null ? latest.getRuleHealthScore() : 90.0);
            item.put("mlFailureProbability", latest != null && latest.getFailureProbability() != null ? latest.getFailureProbability() : 0.05);
            item.put("riskLevel", latest != null ? latest.getRiskLevel() : "LOW");
            item.put("lastRecordedAt", latest != null ? latest.getRecordedAt() : a.getCreatedAt());
            return item;
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listMaintenanceRecommendations(Pageable pageable) {
        Specification<AgentRecommendation> spec = (root, q, cb) -> cb.equal(root.get("agentName"), "MAINTENANCE_AGENT");
        return PageResponse.from(recommendationRepository.findAll(spec, pageable), r -> Map.of(
                "id", r.getId(),
                "facilityId", r.getFacility().getId(),
                "assetTag", r.getAsset() != null ? r.getAsset().getAssetTag() : "",
                "scheduleWindow", r.getCategory(),
                "priority", r.getPriority(),
                "status", r.getStatus(),
                "title", r.getTitle(),
                "description", r.getRecommendationText(),
                "createdAt", r.getCreatedAt()
        ));
    }

    public Map<String, Object> getModelMetrics() {
        return mlClient.getMetrics().orElse(Map.of(
                "status", "ML_SERVICE_UNREACHABLE",
                "message", "FastAPI ML service did not respond to /maintenance/metrics"
        ));
    }

    private MaintAnalyzeResp fallbackAnalysis(Asset asset, int wear, double torque, double procTemp, double airTemp) {
        double score = Math.max(0.0, 100.0 - (wear / 240.0) * 35.0 - (torque > 55 ? 25.0 : 0.0) - (procTemp - airTemp < 8.6 ? 20.0 : 0.0));
        String risk = score < 45 ? "CRITICAL" : (score < 65 ? "HIGH" : (score < 82 ? "MEDIUM" : "LOW"));
        return new MaintAnalyzeResp(
                asset.getId().toString(),
                asset.getAssetTag(),
                "LOW".equals(risk) ? "HEALTHY" : "DEGRADED",
                risk,
                Math.round(score * 10.0) / 10.0,
                Map.of("final_rule_health_score", score),
                "Rule-based fallback health score (ML service offline).",
                "CRITICAL".equals(risk) ? 0.78 : ("HIGH".equals(risk) ? 0.45 : 0.08),
                "CRITICAL".equals(risk),
                0.775,
                List.of("Fallback threshold evaluation"),
                List.of("FastAPI ML service offline; evaluated via deterministic rule thresholds."),
                "CRITICAL".equals(risk) ? "IMMEDIATE_WITHIN_24H" : "ROUTINE_30D",
                "HIGH".equals(risk) || "CRITICAL".equals(risk),
                "HIGH".equals(risk) || "CRITICAL".equals(risk),
                "FallbackRule",
                "fallback-1.0",
                "Failure-risk probability is an estimate and does not guarantee actual failure.",
                List.of()
        );
    }
}
