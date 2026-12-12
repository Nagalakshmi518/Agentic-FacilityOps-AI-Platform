package com.facilityops.governance;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.governance.AlertService.AlertDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    public record CreateAlertRequest(
            @NotNull UUID facilityId,
            UUID assetId,
            @NotBlank String sourceAgent,
            @NotBlank String severity,
            @NotBlank String title,
            @NotBlank String message
    ) {}

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AlertDto>> list(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String sourceAgent,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(alertService.listAlerts(
                facilityId, status, severity, sourceAgent,
                PageRequest.of(page, Math.min(size, 100), Sort.by("triggeredAt").descending())
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<AlertDto> create(@Valid @RequestBody CreateAlertRequest req) {
        return ApiResponse.ok(alertService.createManualAlert(
                req.facilityId(), req.assetId(), req.sourceAgent(), req.severity(), req.title(), req.message()
        ));
    }

    @PatchMapping("/{id}/acknowledge")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<AlertDto> acknowledge(@PathVariable UUID id, Authentication auth) {
        return ApiResponse.ok(alertService.acknowledge(id, auth.getName()));
    }

    @PatchMapping("/{id}/resolve")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<AlertDto> resolve(@PathVariable UUID id) {
        return ApiResponse.ok(alertService.resolve(id));
    }
}
