package com.facilityops.governance;

import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import com.facilityops.intelligence.AgentExecutionService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/agents")
@Transactional
public class AgentOrchestrationController {

    private final AgentExecutionService executionService;
    private final AgentExecutionLogRepository logRepository;
    private final AgentRecommendationRepository recommendationRepository;
    private final UserRepository userRepository;

    public AgentOrchestrationController(
            AgentExecutionService executionService,
            AgentExecutionLogRepository logRepository,
            AgentRecommendationRepository recommendationRepository,
            UserRepository userRepository) {
        this.executionService = executionService;
        this.logRepository = logRepository;
        this.recommendationRepository = recommendationRepository;
        this.userRepository = userRepository;
    }

    @PostMapping("/orchestrate")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> orchestrate(
            @RequestParam(required = false) UUID facilityId,
            Authentication auth) {
        return ApiResponse.ok(executionService.orchestrateAll(facilityId, auth != null ? auth.getName() : null));
    }

    public record AgentLogDto(
            UUID id, UUID facilityId, String facilityName, String agentName, String executionStatus,
            String correlationId, int inputRecordsProcessed, int recommendationsGenerated,
            int alertsTriggered, long durationMs, String summary, Instant executedAt
    ) {}

    public record RecommendationDto(
            UUID id, UUID facilityId, String facilityName, String agentName, String category,
            String priority, String status, String title, String recommendationText,
            double estimatedSavingsUsd, double confidenceScore, Instant createdAt
    ) {}

    @GetMapping("/logs")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<AgentLogDto>> listLogs(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<AgentExecutionLog> spec = (root, query, cb) ->
                facilityId != null ? cb.equal(root.get("facility").get("id"), facilityId) : cb.conjunction();
        var pg = logRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("executedAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, l -> new AgentLogDto(
                l.getId(), l.getFacility().getId(), l.getFacility().getName(),
                l.getAgentName(), l.getExecutionStatus(), l.getCorrelationId(),
                l.getInputRecordsProcessed(), l.getRecommendationsGenerated(),
                l.getAlertsTriggered(), l.getDurationMs(),
                l.getSummary() != null ? l.getSummary() : "", l.getExecutedAt()
        )));
    }

    @GetMapping("/recommendations")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<RecommendationDto>> listRecommendations(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<AgentRecommendation> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = recommendationRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, r -> new RecommendationDto(
                r.getId(), r.getFacility().getId(), r.getFacility().getName(),
                r.getAgentName(), r.getCategory(), r.getPriority(), r.getStatus(),
                r.getTitle(), r.getRecommendationText(), r.getEstimatedSavingsUsd(),
                r.getConfidenceScore() != null ? r.getConfidenceScore() : 0.0, r.getCreatedAt()
        )));
    }

    @PatchMapping("/recommendations/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> updateRecommendationStatus(
            @PathVariable UUID id,
            @RequestParam String status,
            Authentication auth) {
        AgentRecommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RECOMMENDATION_NOT_FOUND", "Recommendation not found"));
        User user = auth != null ? userRepository.findByUsername(auth.getName()).orElse(null) : null;
        rec.setStatus(status.toUpperCase());
        rec.setReviewedBy(user);
        rec.setReviewedAt(Instant.now());
        recommendationRepository.save(rec);
        return ApiResponse.ok(Map.of("id", rec.getId(), "status", rec.getStatus()));
    }
}
