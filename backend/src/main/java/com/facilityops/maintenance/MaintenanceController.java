package com.facilityops.maintenance;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.maintenance.MaintenanceMlClient.MaintAnalyzeReq;
import com.facilityops.maintenance.MaintenanceMlClient.MaintPredictResp;
import com.facilityops.maintenance.MaintenanceService.*;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Transactional
public class MaintenanceController {

    public record CreateWorkOrderRequest(
            @NotNull UUID facilityId, @NotNull UUID assetId, @NotBlank String title,
            @NotBlank String description, @NotBlank String priority, Double estimatedCostUsd
    ) {}

    private final MaintenanceService maintenanceService;
    private final WorkOrderRepository workOrderRepository;
    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;

    public MaintenanceController(
            MaintenanceService maintenanceService,
            WorkOrderRepository workOrderRepository,
            FacilityRepository facilityRepository,
            AssetRepository assetRepository) {
        this.maintenanceService = maintenanceService;
        this.workOrderRepository = workOrderRepository;
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
    }

    @GetMapping("/maintenance")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<MaintenanceDto>> listMaintenance(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(maintenanceService.listMaintenance(
                facilityId, riskLevel,
                PageRequest.of(page, Math.min(size, 100), Sort.by("recordedAt").descending())
        ));
    }

    @PostMapping("/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> createAndAnalyze(@Valid @RequestBody CreateMaintenanceRequest req, Authentication auth) {
        return ApiResponse.ok(maintenanceService.createAndAnalyze(req, auth != null ? auth.getName() : null));
    }

    @PostMapping("/maintenance/analyze")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> analyze(@Valid @RequestBody CreateMaintenanceRequest req, Authentication auth) {
        return ApiResponse.ok(maintenanceService.createAndAnalyze(req, auth != null ? auth.getName() : null));
    }

    @PostMapping("/maintenance/predict")
    public ApiResponse<MaintPredictResp> predict(@Valid @RequestBody MaintAnalyzeReq req) {
        return ApiResponse.ok(maintenanceService.predictOnly(req));
    }

    @GetMapping("/maintenance/health")
    @Transactional(readOnly = true)
    public ApiResponse<List<Map<String, Object>>> healthOverview(@RequestParam(required = false) UUID facilityId) {
        return ApiResponse.ok(maintenanceService.getEquipmentHealthOverview(facilityId));
    }

    @GetMapping("/maintenance/recommendations")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<Map<String, Object>>> recommendations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(maintenanceService.listMaintenanceRecommendations(
                PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending())
        ));
    }

    @GetMapping("/maintenance/metrics")
    public ApiResponse<Map<String, Object>> metrics() {
        return ApiResponse.ok(maintenanceService.getModelMetrics());
    }

    @GetMapping("/work-orders")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<WorkOrderDto>> listWorkOrders(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<WorkOrder> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = workOrderRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, WorkOrderDto::from));
    }

    @PostMapping("/work-orders")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<WorkOrderDto> createWorkOrder(@Valid @RequestBody CreateWorkOrderRequest req) {
        Facility f = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        Asset a = assetRepository.findById(req.assetId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND", "Asset not found"));
        String num = "WO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        WorkOrder saved = workOrderRepository.save(new WorkOrder(
                UUID.randomUUID(), f, a, null, num, req.title(), req.description(),
                req.priority().toUpperCase(), "OPEN", "MANUAL", req.estimatedCostUsd(),
                Instant.now().plus(3, ChronoUnit.DAYS)
        ));
        return ApiResponse.ok(WorkOrderDto.from(saved));
    }

    @PatchMapping("/work-orders/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<WorkOrderDto> updateWorkOrderStatus(@PathVariable UUID id, @RequestParam String status) {
        WorkOrder wo = workOrderRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND", "Work order not found"));
        wo.setStatus(status.toUpperCase());
        if ("COMPLETED".equalsIgnoreCase(status)) wo.setCompletedAt(Instant.now());
        return ApiResponse.ok(WorkOrderDto.from(workOrderRepository.save(wo)));
    }
}
