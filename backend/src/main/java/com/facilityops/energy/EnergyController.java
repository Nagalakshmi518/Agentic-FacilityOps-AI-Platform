package com.facilityops.energy;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.energy.EnergyMlClient.EnergyPredictReq;
import com.facilityops.energy.EnergyMlClient.EnergyPredictResp;
import com.facilityops.energy.EnergyService.CreateEnergyRequest;
import com.facilityops.energy.EnergyService.EnergyUsageDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/energy")
public class EnergyController {

    private final EnergyService energyService;

    public EnergyController(EnergyService energyService) {
        this.energyService = energyService;
    }

    @GetMapping
    public ApiResponse<PageResponse<EnergyUsageDto>> list(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) Boolean anomalyDetected,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(energyService.listEnergy(
                facilityId, anomalyDetected, startDate, endDate, search,
                PageRequest.of(page, Math.min(size, 100), Sort.by("recordedAt").descending())
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> ingestAndAnalyze(@Valid @RequestBody CreateEnergyRequest req, Authentication auth) {
        return ApiResponse.ok(energyService.createAndAnalyze(req, auth.getName()));
    }

    @PostMapping("/analyze")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> analyzeFacility(@RequestParam UUID facilityId, Authentication auth) {
        return ApiResponse.ok(energyService.analyzeLatestForFacility(facilityId, auth.getName()));
    }

    @PostMapping("/predict")
    public ApiResponse<EnergyPredictResp> predict(@Valid @RequestBody EnergyPredictReq req) {
        return ApiResponse.ok(energyService.predictDemand(req));
    }

    @GetMapping("/anomalies")
    public ApiResponse<List<EnergyUsageDto>> anomalies(@RequestParam(defaultValue = "30") int limit) {
        return ApiResponse.ok(energyService.listAnomalies(limit));
    }

    @GetMapping("/recommendations")
    public ApiResponse<PageResponse<Map<String, Object>>> recommendations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(energyService.listEnergyRecommendations(
                PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending())
        ));
    }

    @GetMapping("/metrics")
    public ApiResponse<Map<String, Object>> metrics() {
        return ApiResponse.ok(energyService.getModelMetrics());
    }

    @GetMapping("/report")
    public ApiResponse<Map<String, Object>> report(@RequestParam(required = false) UUID facilityId) {
        return ApiResponse.ok(energyService.getEnergyReport(facilityId));
    }
}
