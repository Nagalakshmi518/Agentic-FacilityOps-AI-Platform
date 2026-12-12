package com.facilityops.cost;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cost")
@Transactional
public class CostController {

    public record CostReportDto(
            UUID id, UUID facilityId, String facilityName, LocalDate reportPeriodStart, LocalDate reportPeriodEnd,
            String periodType, double electricityKwh, double electricityCostUsd, double waterM3, double waterCostUsd,
            double maintenanceCostUsd, double operationalCostUsd, double totalCostUsd, double projectedSavingsUsd,
            String tariffTier, String dataSource
    ) {
        static CostReportDto from(CostReport c) {
            return new CostReportDto(
                    c.getId(), c.getFacility().getId(), c.getFacility().getName(),
                    c.getReportPeriodStart(), c.getReportPeriodEnd(), c.getPeriodType(),
                    c.getElectricityKwh(), c.getElectricityCostUsd(), c.getWaterM3(), c.getWaterCostUsd(),
                    c.getMaintenanceCostUsd(), c.getOperationalCostUsd(), c.getTotalCostUsd(),
                    c.getProjectedSavingsUsd(), c.getTariffTier(), c.getDataSource()
            );
        }
    }

    public record CreateCostReportRequest(
            @NotNull UUID facilityId, LocalDate reportPeriodStart, LocalDate reportPeriodEnd,
            @NotBlank String periodType, @Min(0) double electricityKwh, @Min(0) double electricityCostUsd,
            @Min(0) double waterM3, @Min(0) double waterCostUsd, @Min(0) double maintenanceCostUsd,
            @Min(0) double operationalCostUsd, @Min(0) double projectedSavingsUsd, @NotBlank String tariffTier
    ) {}

    private final CostReportRepository costReportRepository;
    private final FacilityRepository facilityRepository;

    public CostController(CostReportRepository costReportRepository, FacilityRepository facilityRepository) {
        this.costReportRepository = costReportRepository;
        this.facilityRepository = facilityRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<CostReportDto>> list(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String tariffTier,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<CostReport> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (tariffTier != null && !tariffTier.isBlank()) p.add(cb.equal(root.get("tariffTier"), tariffTier.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = costReportRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("reportPeriodStart").descending()));
        return ApiResponse.ok(PageResponse.from(pg, CostReportDto::from));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<CostReportDto> create(@Valid @RequestBody CreateCostReportRequest req) {
        Facility f = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        LocalDate start = req.reportPeriodStart() != null ? req.reportPeriodStart() : LocalDate.now();
        LocalDate end = req.reportPeriodEnd() != null ? req.reportPeriodEnd() : start;
        double total = Math.round((req.electricityCostUsd() + req.waterCostUsd() + req.maintenanceCostUsd() + req.operationalCostUsd()) * 100.0) / 100.0;
        CostReport saved = costReportRepository.save(new CostReport(
                UUID.randomUUID(), f, start, end, req.periodType().toUpperCase(),
                req.electricityKwh(), req.electricityCostUsd(), req.waterM3(), req.waterCostUsd(),
                req.maintenanceCostUsd(), req.operationalCostUsd(), total, req.projectedSavingsUsd(),
                req.tariffTier().toUpperCase(), "SYNTHETIC_GENERATED"
        ));
        return ApiResponse.ok(CostReportDto.from(saved));
    }
}
