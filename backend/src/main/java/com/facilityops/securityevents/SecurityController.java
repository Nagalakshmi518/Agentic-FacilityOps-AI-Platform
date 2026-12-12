package com.facilityops.securityevents;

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
@RequestMapping("/api/v1/security")
@Transactional
public class SecurityController {

    public record SecurityEventDto(
            UUID id, UUID facilityId, String facilityName, String zoneName, Instant eventTime,
            String badgeId, String eventType, boolean afterHours, double doorHeldSeconds,
            Double anomalyScore, String severity, String description, String dataSource
    ) {
        static SecurityEventDto from(SecurityEvent e) {
            return new SecurityEventDto(
                    e.getId(), e.getFacility().getId(), e.getFacility().getName(), e.getZoneName(),
                    e.getEventTime(), e.getBadgeId(), e.getEventType(), e.isAfterHours(),
                    e.getDoorHeldSeconds(), e.getAnomalyScore(), e.getSeverity(), e.getDescription(), e.getDataSource()
            );
        }
    }

    public record CreateSecurityEventRequest(
            @NotNull UUID facilityId, @NotBlank String zoneName, Instant eventTime, String badgeId,
            @NotBlank String eventType, boolean afterHours, @Min(0) double doorHeldSeconds,
            @NotBlank String severity, String description, String dataSource
    ) {}

    private final SecurityEventRepository securityEventRepository;
    private final FacilityRepository facilityRepository;

    public SecurityController(SecurityEventRepository securityEventRepository, FacilityRepository facilityRepository) {
        this.securityEventRepository = securityEventRepository;
        this.facilityRepository = facilityRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<SecurityEventDto>> list(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<SecurityEvent> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (severity != null && !severity.isBlank()) p.add(cb.equal(root.get("severity"), severity.toUpperCase()));
            if (eventType != null && !eventType.isBlank()) p.add(cb.equal(root.get("eventType"), eventType.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = securityEventRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("eventTime").descending()));
        return ApiResponse.ok(PageResponse.from(pg, SecurityEventDto::from));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<SecurityEventDto> create(@Valid @RequestBody CreateSecurityEventRequest req) {
        Facility f = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        SecurityEvent saved = securityEventRepository.save(new SecurityEvent(
                UUID.randomUUID(), f, null, req.zoneName(),
                req.eventTime() != null ? req.eventTime() : Instant.now(),
                req.badgeId(), req.eventType().toUpperCase(), req.afterHours(), req.doorHeldSeconds(),
                null, req.severity().toUpperCase(), req.description(),
                req.dataSource() != null ? req.dataSource() : "SYNTHETIC_IOT"
        ));
        return ApiResponse.ok(SecurityEventDto.from(saved));
    }
}
