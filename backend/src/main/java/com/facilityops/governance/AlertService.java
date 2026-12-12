package com.facilityops.governance;

import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.facility.Asset;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class AlertService {

    public record AlertDto(
            UUID id, UUID facilityId, String facilityName, UUID assetId, String assetTag,
            String sourceAgent, String severity, String status, String title, String message,
            String acknowledgedBy, Instant triggeredAt, Instant acknowledgedAt, Instant resolvedAt
    ) {
        public static AlertDto from(Alert a) {
            return new AlertDto(
                    a.getId(), a.getFacility().getId(), a.getFacility().getName(),
                    a.getAsset() != null ? a.getAsset().getId() : null,
                    a.getAsset() != null ? a.getAsset().getAssetTag() : null,
                    a.getSourceAgent(), a.getSeverity(), a.getStatus(), a.getTitle(), a.getMessage(),
                    a.getAcknowledgedBy() != null ? a.getAcknowledgedBy().getUsername() : null,
                    a.getTriggeredAt(), a.getAcknowledgedAt(), a.getResolvedAt()
            );
        }
    }

    private final AlertRepository alertRepository;
    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;
    private final UserRepository userRepository;

    public AlertService(AlertRepository alertRepository, FacilityRepository facilityRepository,
                        AssetRepository assetRepository, UserRepository userRepository) {
        this.alertRepository = alertRepository;
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AlertDto> listAlerts(UUID facilityId, String status, String severity, String sourceAgent, Pageable pageable) {
        Specification<Alert> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status.toUpperCase()));
            if (severity != null && !severity.isBlank()) p.add(cb.equal(root.get("severity"), severity.toUpperCase()));
            if (sourceAgent != null && !sourceAgent.isBlank()) p.add(cb.equal(root.get("sourceAgent"), sourceAgent.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.from(alertRepository.findAll(spec, pageable), AlertDto::from);
    }

    public AlertDto createManualAlert(UUID facilityId, UUID assetId, String sourceAgent, String severity, String title, String message) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        Asset asset = assetId != null ? assetRepository.findById(assetId).orElse(null) : null;
        Alert saved = alertRepository.save(new Alert(
                UUID.randomUUID(), facility, asset, sourceAgent.toUpperCase(), severity.toUpperCase(), "OPEN", title, message, Instant.now()
        ));
        return AlertDto.from(saved);
    }

    public Optional<Alert> raiseAgentAlert(Facility facility, Asset asset, String sourceAgent, String severity, String title, String message) {
        if (alertRepository.existsByFacilityIdAndSourceAgentAndTitleAndStatusIn(
                facility.getId(), sourceAgent, title, List.of("OPEN", "ACKNOWLEDGED"))) {
            return Optional.empty();
        }
        return Optional.of(alertRepository.save(new Alert(
                UUID.randomUUID(), facility, asset, sourceAgent, severity, "OPEN", title, message, Instant.now()
        )));
    }

    public AlertDto acknowledge(UUID id, String username) {
        Alert alert = alertRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert not found"));
        User user = userRepository.findByUsername(username).orElse(null);
        alert.setStatus("ACKNOWLEDGED");
        alert.setAcknowledgedBy(user);
        alert.setAcknowledgedAt(Instant.now());
        return AlertDto.from(alertRepository.save(alert));
    }

    public AlertDto resolve(UUID id) {
        Alert alert = alertRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert not found"));
        alert.setStatus("RESOLVED");
        alert.setResolvedAt(Instant.now());
        return AlertDto.from(alertRepository.save(alert));
    }
}
