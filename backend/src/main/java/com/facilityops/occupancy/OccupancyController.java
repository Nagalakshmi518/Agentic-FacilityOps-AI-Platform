package com.facilityops.occupancy;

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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/occupancy")
@Transactional
public class OccupancyController {

    public record OccupancyDto(
            UUID id, UUID facilityId, String facilityName, String zoneName, Instant recordedAt,
            int occupiedCount, int capacity, double utilizationPct, Double co2Ppm, Double temperatureC,
            Double humidityPct, Double lightLux, Integer predictedOccupiedCount, String dataSource
    ) {
        static OccupancyDto from(OccupancyRecord r) {
            return new OccupancyDto(
                    r.getId(), r.getFacility().getId(), r.getFacility().getName(), r.getZoneName(),
                    r.getRecordedAt(), r.getOccupiedCount(), r.getCapacity(), r.getUtilizationPct(),
                    r.getCo2Ppm(), r.getTemperatureC(), r.getHumidityPct(), r.getLightLux(),
                    r.getPredictedOccupiedCount(), r.getDataSource()
            );
        }
    }

    public record CreateOccupancyRequest(
            @NotNull UUID facilityId, @NotBlank String zoneName, @Min(0) int occupiedCount, @Min(1) int capacity,
            Double co2Ppm, Double temperatureC, Double humidityPct, Double lightLux, String dataSource
    ) {}

    private final OccupancyRecordRepository occupancyRepository;
    private final FacilityRepository facilityRepository;

    public OccupancyController(OccupancyRecordRepository occupancyRepository, FacilityRepository facilityRepository) {
        this.occupancyRepository = occupancyRepository;
        this.facilityRepository = facilityRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<OccupancyDto>> list(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String zoneName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<OccupancyRecord> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (zoneName != null && !zoneName.isBlank()) p.add(cb.like(cb.lower(root.get("zoneName")), "%" + zoneName.toLowerCase() + "%"));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = occupancyRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("recordedAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, OccupancyDto::from));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<OccupancyDto> create(@Valid @RequestBody CreateOccupancyRequest req) {
        Facility f = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        double util = Math.min(100.0, Math.round((req.occupiedCount() * 100.0 / req.capacity()) * 10.0) / 10.0);
        OccupancyRecord saved = occupancyRepository.save(new OccupancyRecord(
                UUID.randomUUID(), f, req.zoneName(), Instant.now(), req.occupiedCount(), req.capacity(), util,
                req.co2Ppm(), req.temperatureC(), req.humidityPct(), req.lightLux(), null,
                req.dataSource() != null ? req.dataSource() : "SYNTHETIC_IOT"
        ));
        return ApiResponse.ok(OccupancyDto.from(saved));
    }
}
