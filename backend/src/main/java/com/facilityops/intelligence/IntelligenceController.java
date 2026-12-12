package com.facilityops.intelligence;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.governance.AgentExecutionLogRepository;
import com.facilityops.governance.AgentRecommendationRepository;
import com.facilityops.governance.AlertRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/intelligence")
@Transactional
public class IntelligenceController {

    private final AgentExecutionService executionService;
    private final AgentStatusTracker statusTracker;
    private final AlertEmailNotificationService emailService;
    private final FacilityRepository facilityRepository;
    private final AgentExecutionLogRepository logRepository;
    private final AgentRecommendationRepository recommendationRepository;
    private final AlertRepository alertRepository;

    public IntelligenceController(
            AgentExecutionService executionService,
            AgentStatusTracker statusTracker,
            AlertEmailNotificationService emailService,
            FacilityRepository facilityRepository,
            AgentExecutionLogRepository logRepository,
            AgentRecommendationRepository recommendationRepository,
            AlertRepository alertRepository) {
        this.executionService = executionService;
        this.statusTracker = statusTracker;
        this.emailService = emailService;
        this.facilityRepository = facilityRepository;
        this.logRepository = logRepository;
        this.recommendationRepository = recommendationRepository;
        this.alertRepository = alertRepository;
    }

    @PostMapping("/orchestrate")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<Map<String, Object>> orchestrate(
            @RequestParam(required = false) UUID facilityId,
            Authentication auth) {
        return ApiResponse.ok(executionService.orchestrateAll(facilityId, auth != null ? auth.getName() : null));
    }

    @GetMapping("/status")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> status(@RequestParam(required = false) UUID facilityId) {
        Object agents = facilityId != null ? statusTracker.getForFacility(facilityId) : statusTracker.getAll();
        return ApiResponse.ok(Map.of(
                "trackedAgents", AgentStatusTracker.ALL_AGENTS,
                "statuses", agents,
                "emailNotificationConfig", emailService.getConfigStatus()
        ));
    }

    @GetMapping("/overview")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> overview(@RequestParam(required = false) UUID facilityId) {
        var recentLogs = logRepository.findAll(PageRequest.of(0, 15, Sort.by("executedAt").descending())).getContent();
        var recentRecs = recommendationRepository.findAll(PageRequest.of(0, 15, Sort.by("createdAt").descending())).getContent();
        var openAlerts = alertRepository.countByStatusIn(List.of("OPEN", "ACKNOWLEDGED"));

        return ApiResponse.ok(Map.of(
                "facilitiesCount", facilityRepository.count(),
                "openAlertsCount", openAlerts,
                "healthFormula", AgentResultService.HEALTH_FORMULA_DOC,
                "emailNotificationConfig", emailService.getConfigStatus(),
                "agentStatuses", facilityId != null ? statusTracker.getForFacility(facilityId) : statusTracker.getAll(),
                "recentExecutionLogs", recentLogs.stream().map(l -> Map.of(
                        "id", l.getId(),
                        "facilityName", l.getFacility().getName(),
                        "agentName", l.getAgentName(),
                        "status", l.getExecutionStatus(),
                        "durationMs", l.getDurationMs(),
                        "summary", l.getSummary() != null ? l.getSummary() : "",
                        "errorMessage", l.getErrorMessage() != null ? l.getErrorMessage() : "",
                        "executedAt", l.getExecutedAt()
                )).toList(),
                "prioritizedRecommendations", recentRecs.stream().map(r -> Map.of(
                        "id", r.getId(),
                        "facilityName", r.getFacility().getName(),
                        "agentName", r.getAgentName(),
                        "priority", r.getPriority(),
                        "status", r.getStatus(),
                        "title", r.getTitle(),
                        "recommendationText", r.getRecommendationText(),
                        "estimatedSavingsUsd", r.getEstimatedSavingsUsd()
                )).toList()
        ));
    }
}
