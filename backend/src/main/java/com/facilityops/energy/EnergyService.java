package com.facilityops.energy;

import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.energy.EnergyMlClient.*;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.*;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;

@Service
@Transactional
public class EnergyService {

    public record EnergyUsageDto(
            UUID id, UUID facilityId, String facilityName, UUID assetId, String assetTag,
            String zoneName, Instant recordedAt, double consumptionKwh, Double predictedKwh,
            double peakDemandKw, Double powerFactor, Double outdoorTempC,
            double waterM3, Double hvacKwh, boolean anomalyDetected, String dataSource
    ) {
        public static EnergyUsageDto from(EnergyUsage e) {
            return new EnergyUsageDto(
                    e.getId(), e.getFacility().getId(), e.getFacility().getName(),
                    e.getAsset() != null ? e.getAsset().getId() : null,
                    e.getAsset() != null ? e.getAsset().getAssetTag() : null,
                    e.getZoneName(), e.getRecordedAt(), e.getConsumptionKwh(), e.getPredictedKwh(),
                    e.getPeakDemandKw(), e.getPowerFactor(), e.getOutdoorTempC(),
                    e.getWaterM3(), e.getHvacKwh(), e.isAnomalyDetected(), e.getDataSource()
            );
        }
    }

    public record CreateEnergyRequest(
            UUID facilityId,
            UUID assetId,
            String zoneName,
            Instant recordedAt,
            double consumptionKwh,
            double peakDemandKw,
            Double powerFactor,
            Double outdoorTempC,
            Double waterM3,
            Double hvacKwh,
            Double expectedBaselineKwh,
            Integer occupancyCount,
            String dataSource
    ) {}

    private final EnergyUsageRepository energyRepository;
    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final EnergyMlClient mlClient;
    private final AgentExecutionLogRepository logRepository;
    private final AgentRecommendationRepository recommendationRepository;
    private final AlertService alertService;

    public EnergyService(
            EnergyUsageRepository energyRepository,
            FacilityRepository facilityRepository,
            AssetRepository assetRepository,
            UserRepository userRepository,
            EnergyMlClient mlClient,
            AgentExecutionLogRepository logRepository,
            AgentRecommendationRepository recommendationRepository,
            AlertService alertService) {
        this.energyRepository = energyRepository;
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
        this.mlClient = mlClient;
        this.logRepository = logRepository;
        this.recommendationRepository = recommendationRepository;
        this.alertService = alertService;
    }

    @Transactional(readOnly = true)
    public PageResponse<EnergyUsageDto> listEnergy(
            UUID facilityId, Boolean anomalyDetected, Instant startDate, Instant endDate, String search, Pageable pageable) {
        Specification<EnergyUsage> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (anomalyDetected != null) p.add(cb.equal(root.get("anomalyDetected"), anomalyDetected));
            if (startDate != null) p.add(cb.greaterThanOrEqualTo(root.get("recordedAt"), startDate));
            if (endDate != null) p.add(cb.lessThanOrEqualTo(root.get("recordedAt"), endDate));
            if (search != null && !search.isBlank()) {
                String like = "%" + search.toLowerCase() + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("zoneName")), like),
                        cb.like(cb.lower(root.get("dataSource")), like)
                ));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.from(energyRepository.findAll(spec, pageable), EnergyUsageDto::from);
    }

    public Map<String, Object> createAndAnalyze(CreateEnergyRequest req, String username) {
        long startMs = System.currentTimeMillis();
        Facility facility = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        Asset asset = req.assetId() != null ? assetRepository.findById(req.assetId()).orElse(null) : null;
        User user = username != null ? userRepository.findByUsername(username).orElse(null) : null;

        Instant recordedAt = req.recordedAt() != null ? req.recordedAt() : Instant.now();
        List<EnergyUsage> recent = energyRepository.findByFacilityIdOrderByRecordedAtDesc(facility.getId(), PageRequest.of(0, 3));
        double lag1h = recent.isEmpty() ? req.consumptionKwh() : recent.get(0).getConsumptionKwh();
        double roll3h = recent.isEmpty() ? req.consumptionKwh() : recent.stream().mapToDouble(EnergyUsage::getConsumptionKwh).average().orElse(req.consumptionKwh());
        double expectedBaseline = req.expectedBaselineKwh() != null ? req.expectedBaselineKwh() : roll3h;

        ZonedDateTime zdt = recordedAt.atZone(ZoneOffset.UTC);
        double pf = req.powerFactor() != null ? req.powerFactor() : 0.94;
        double waterM3 = req.waterM3() != null ? req.waterM3() : 0.0;

        EnergyAnalyzeReq analyzeReq = new EnergyAnalyzeReq(
                facility.getId().toString(),
                req.zoneName(),
                recordedAt.toString(),
                req.consumptionKwh(),
                expectedBaseline,
                lag1h,
                roll3h,
                Math.round(req.consumptionKwh() * Math.tan(Math.acos(Math.max(0.5, pf))) * 0.01 * 100.0) / 100.0,
                235.0,
                pf,
                req.hvacKwh(),
                waterM3,
                12.0,
                zdt.getHour(),
                req.occupancyCount() != null ? req.occupancyCount() : 25,
                req.dataSource() != null ? req.dataSource() : "SYNTHETIC_IOT"
        );

        EnergyAnalyzeResp analysis = mlClient.analyze(analyzeReq)
                .orElseGet(() -> fallbackAnalysis(facility, req, expectedBaseline));

        EnergyPredictResp forecast = mlClient.predict(new EnergyPredictReq(
                facility.getId().toString(),
                req.zoneName(),
                zdt.getHour(),
                zdt.getDayOfWeek().getValue() - 1,
                zdt.getMonthValue(),
                zdt.getDayOfWeek().getValue() >= 6,
                lag1h,
                lag1h,
                roll3h,
                expectedBaseline,
                waterM3
        )).orElse(null);

        EnergyUsage saved = energyRepository.save(new EnergyUsage(
                UUID.randomUUID(),
                facility,
                asset,
                req.zoneName(),
                recordedAt,
                req.consumptionKwh(),
                forecast != null ? forecast.predictedKwh() : expectedBaseline,
                req.peakDemandKw(),
                pf,
                req.outdoorTempC(),
                waterM3,
                req.hvacKwh(),
                analysis.anomalyDetected(),
                req.dataSource() != null ? req.dataSource() : "SYNTHETIC_IOT"
        ));

        int alertsTriggered = 0;
        if (analysis.alertRecommended() || analysis.anomalyDetected()) {
            String msg = String.join(" ", analysis.wastageReasons());
            if (msg.isBlank()) msg = "Energy anomaly score " + analysis.anomalyScore() + " in " + req.zoneName();
            var alertOpt = alertService.raiseAgentAlert(
                    facility,
                    asset,
                    "ENERGY",
                    analysis.alertSeverity(),
                    "Energy Anomaly in " + req.zoneName(),
                    msg
            );
            if (alertOpt.isPresent()) alertsTriggered++;
        }

        String corrId = Optional.ofNullable(MDC.get("correlationId")).orElse(UUID.randomUUID().toString().substring(0, 8));
        AgentExecutionLog execLog = logRepository.save(new AgentExecutionLog(
                UUID.randomUUID(),
                facility,
                user,
                "ENERGY_AGENT",
                "COMPLETED",
                corrId,
                recent.size() + 1,
                analysis.recommendations().size(),
                alertsTriggered,
                System.currentTimeMillis() - startMs,
                analysis.hvacAnalysis() + " | Status: " + analysis.electricityStatus(),
                null
        ));

        for (EnergyRecItem rec : analysis.recommendations()) {
            recommendationRepository.save(new AgentRecommendation(
                    UUID.randomUUID(),
                    execLog,
                    facility,
                    asset,
                    "ENERGY_AGENT",
                    rec.category(),
                    rec.priority(),
                    "PENDING",
                    rec.title(),
                    rec.description(),
                    rec.estimatedSavingsUsd(),
                    1.0 - Math.min(0.45, analysis.anomalyScore() * 0.25)
            ));
        }

        return Map.of(
                "reading", EnergyUsageDto.from(saved),
                "analysis", analysis,
                "forecast", forecast != null ? forecast : Map.of("predicted_kwh", expectedBaseline, "source", "FALLBACK"),
                "alertsTriggered", alertsTriggered
        );
    }

    public Map<String, Object> analyzeLatestForFacility(UUID facilityId, String username) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        List<EnergyUsage> recent = energyRepository.findByFacilityIdOrderByRecordedAtDesc(facility.getId(), PageRequest.of(0, 3));
        if (recent.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_ENERGY_READINGS", "No energy readings found for facility");
        }
        EnergyUsage latest = recent.get(0);
        return createAndAnalyze(new CreateEnergyRequest(
                facility.getId(),
                latest.getAsset() != null ? latest.getAsset().getId() : null,
                latest.getZoneName(),
                latest.getRecordedAt(),
                latest.getConsumptionKwh(),
                latest.getPeakDemandKw(),
                latest.getPowerFactor(),
                latest.getOutdoorTempC(),
                latest.getWaterM3(),
                latest.getHvacKwh(),
                latest.getPredictedKwh(),
                25,
                latest.getDataSource()
        ), username);
    }

    public EnergyPredictResp predictDemand(EnergyPredictReq req) {
        double fallbackVal = req.rolling3hMeanKwh() > 0 ? req.rolling3hMeanKwh() : req.lag1hKwh();
        return mlClient.predict(req).orElse(new EnergyPredictResp(
                req.facilityId(),
                req.zoneName(),
                Math.round(fallbackVal * 100.0) / 100.0,
                req.lag1hKwh(),
                req.recentWaterM3(),
                0.0,
                "FallbackPersistenceBaseline",
                "fallback-1.0"
        ));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEnergyReport(UUID facilityId) {
        List<EnergyUsage> rows = facilityId != null
                ? energyRepository.findByFacilityIdOrderByRecordedAtDesc(facilityId, PageRequest.of(0, 200))
                : energyRepository.findAll(PageRequest.of(0, 200, Sort.by("recordedAt").descending())).getContent();

        double totalKwh = rows.stream().mapToDouble(EnergyUsage::getConsumptionKwh).sum();
        double totalWater = rows.stream().mapToDouble(EnergyUsage::getWaterM3).sum();
        double totalHvac = rows.stream().mapToDouble(r -> r.getHvacKwh() != null ? r.getHvacKwh() : 0.0).sum();
        long anomalies = rows.stream().filter(EnergyUsage::isAnomalyDetected).count();
        double avgPf = rows.stream().mapToDouble(r -> r.getPowerFactor() != null ? r.getPowerFactor() : 0.94).average().orElse(0.94);

        return Map.of(
                "totalReadings", rows.size(),
                "totalElectricityKwh", Math.round(totalKwh * 100.0) / 100.0,
                "totalWaterM3", Math.round(totalWater * 100.0) / 100.0,
                "totalHvacKwh", Math.round(totalHvac * 100.0) / 100.0,
                "hvacSharePct", totalKwh > 0 ? Math.round((totalHvac / totalKwh) * 1000.0) / 10.0 : 0.0,
                "anomaliesDetected", anomalies,
                "avgPowerFactor", Math.round(avgPf * 1000.0) / 1000.0
        );
    }

    @Transactional(readOnly = true)
    public List<EnergyUsageDto> listAnomalies(int limit) {
        return energyRepository.findByAnomalyDetectedTrueOrderByRecordedAtDesc(PageRequest.of(0, Math.min(limit, 100)))
                .stream().map(EnergyUsageDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listEnergyRecommendations(Pageable pageable) {
        Specification<AgentRecommendation> spec = (root, query, cb) -> cb.equal(root.get("agentName"), "ENERGY_AGENT");
        return PageResponse.from(recommendationRepository.findAll(spec, pageable), r -> Map.of(
                "id", r.getId(),
                "facilityId", r.getFacility().getId(),
                "facilityName", r.getFacility().getName(),
                "category", r.getCategory(),
                "priority", r.getPriority(),
                "status", r.getStatus(),
                "title", r.getTitle(),
                "recommendationText", r.getRecommendationText(),
                "estimatedSavingsUsd", r.getEstimatedSavingsUsd(),
                "createdAt", r.getCreatedAt()
        ));
    }

    public Map<String, Object> getModelMetrics() {
        return mlClient.getMetrics().orElse(Map.of(
                "status", "ML_SERVICE_UNREACHABLE",
                "message", "FastAPI ML service did not respond to /energy/metrics"
        ));
    }

    private EnergyAnalyzeResp fallbackAnalysis(Facility f, CreateEnergyRequest req, double baseline) {
        boolean spike = req.consumptionKwh() > baseline * 1.40;
        return new EnergyAnalyzeResp(
                f.getId().toString(),
                req.zoneName(),
                spike,
                spike ? 0.78 : 0.15,
                spike,
                spike ? List.of("Fallback threshold exceeded (>40% over baseline); FastAPI offline.") : List.of(),
                spike ? "ANOMALY" : "NORMAL",
                "NORMAL",
                req.waterM3() != null ? req.waterM3() : 0.0,
                null,
                "Fallback HVAC check (ML service offline).",
                spike,
                spike ? "HIGH" : "LOW",
                "fallback-1.0",
                List.of()
        );
    }
}
