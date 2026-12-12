package com.facilityops.intelligence;

import com.facilityops.cost.CostMlClient.CostAnalyzeResp;
import com.facilityops.energy.EnergyMlClient.EnergyAnalyzeResp;
import com.facilityops.facility.Facility;
import com.facilityops.governance.*;
import com.facilityops.maintenance.MaintenanceMlClient.MaintAnalyzeResp;
import com.facilityops.occupancy.OccupancyMlClient.OccupancyAnalyzeResp;
import com.facilityops.securityevents.SecurityMlClient.SecurityAnalyzeResp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class AgentResultService {

    public static final String HEALTH_FORMULA_DOC =
            "Facility Health Score = clamp(100 - EnergyPenalty(0..25) - MaintenancePenalty(0..25) "
                    + "- OccupancyPenalty(0..15) - SecurityPenalty(0..20) - CostPenalty(0..15) "
                    + "- OverlapPenalty(5 per cross-agent overlap), 0, 100).";

    public record AgentOutcome<T>(String agentName, boolean succeeded, T payload, String errorMessage, int attemptsUsed, long durationMs) {}

    public record FacilityIntelligenceBundle(
            Facility facility,
            AgentOutcome<EnergyAnalyzeResp> energy,
            AgentOutcome<MaintAnalyzeResp> maintenance,
            AgentOutcome<OccupancyAnalyzeResp> occupancy,
            AgentOutcome<SecurityAnalyzeResp> security,
            AgentOutcome<CostAnalyzeResp> cost
    ) {}

    private final AlertService alertService;
    private final AlertEmailNotificationService emailService;
    private final AgentRecommendationRepository recommendationRepository;

    public AgentResultService(
            AlertService alertService,
            AlertEmailNotificationService emailService,
            AgentRecommendationRepository recommendationRepository) {
        this.alertService = alertService;
        this.emailService = emailService;
        this.recommendationRepository = recommendationRepository;
    }

    public Map<String, Object> aggregateAndPersist(
            FacilityIntelligenceBundle bundle,
            Map<String, AgentExecutionLog> execLogs) {
        Facility facility = bundle.facility();
        List<String> anomalies = new ArrayList<>();
        List<String> overlaps = new ArrayList<>();
        List<Map<String, Object>> priorityRecs = new ArrayList<>();
        List<String> emailStatuses = new ArrayList<>();
        int alertsRaised = 0;

        // 1. Domain Health Penalties & Alerts
        double energyPenalty = 0.0;
        if (bundle.energy().succeeded() && bundle.energy().payload() != null) {
            EnergyAnalyzeResp e = bundle.energy().payload();
            if (e.anomalyDetected()) {
                energyPenalty = Math.min(25.0, 12.0 + e.anomalyScore() * 13.0);
                anomalies.add("ENERGY: Abnormal energy usage (" + e.electricityStatus() + ") in " + e.zoneName());
                alertsRaised += triggerAlertAndEmail(facility, "ENERGY", e.alertSeverity(),
                        "Abnormal Energy Usage: " + e.zoneName(),
                        String.join("; ", e.wastageReasons()), emailStatuses);
            } else if (e.wastageDetected()) {
                energyPenalty = 8.0;
                anomalies.add("ENERGY: Wastage warning in " + e.zoneName());
            }
            e.recommendations().forEach(r -> addRec(priorityRecs, execLogs.get("ENERGY_AGENT"), facility,
                    "ENERGY_AGENT", r.category(), r.priority(), r.title(), r.description(), r.estimatedSavingsUsd(), 0.85));
        } else {
            energyPenalty = 10.0;
            anomalies.add("ENERGY_AGENT unavailable: " + bundle.energy().errorMessage());
        }

        double maintPenalty = 0.0;
        if (bundle.maintenance().succeeded() && bundle.maintenance().payload() != null) {
            MaintAnalyzeResp m = bundle.maintenance().payload();
            maintPenalty = Math.min(25.0, (100.0 - m.ruleHealthScore()) * 0.25);
            if ("HIGH".equals(m.riskLevel()) || "CRITICAL".equals(m.riskLevel())) {
                anomalies.add("MAINTENANCE: " + m.assetTag() + " at " + m.riskLevel() + " failure risk");
                alertsRaised += triggerAlertAndEmail(facility, "MAINTENANCE",
                        "CRITICAL".equals(m.riskLevel()) ? "CRITICAL" : "HIGH",
                        "Equipment Maintenance Risk: " + m.assetTag(),
                        String.join("; ", m.explainableReasons()), emailStatuses);
            }
            m.recommendations().forEach(r -> addRec(priorityRecs, execLogs.get("MAINTENANCE_AGENT"), facility,
                    "MAINTENANCE_AGENT", r.scheduleWindow(), "URGENT".equals(r.priority()) ? "CRITICAL" : r.priority(),
                    r.title(), r.description(), 0.0, 1.0 - m.mlFailureProbability() * 0.2));
        } else {
            maintPenalty = 10.0;
            anomalies.add("MAINTENANCE_AGENT unavailable: " + bundle.maintenance().errorMessage());
        }

        double occPenalty = 0.0;
        if (bundle.occupancy().succeeded() && bundle.occupancy().payload() != null) {
            OccupancyAnalyzeResp o = bundle.occupancy().payload();
            if (o.overcrowdingDetected()) {
                occPenalty = o.iaqWarning() ? 15.0 : 11.0;
                anomalies.add("OCCUPANCY: Overcrowding in " + o.zoneName() + " (" + o.utilizationPct() + "%)");
                alertsRaised += triggerAlertAndEmail(facility, "OCCUPANCY", o.alertSeverity(),
                        "Zone Overcrowding Detected: " + o.zoneName(),
                        String.join(" ", o.findings()), emailStatuses);
            } else if (o.iaqWarning()) {
                occPenalty = 8.0;
                anomalies.add("OCCUPANCY: Indoor CO2 warning in " + o.zoneName());
            }
            addRec(priorityRecs, execLogs.get("OCCUPANCY_AGENT"), facility, "OCCUPANCY_AGENT",
                    o.status(), o.overcrowdingDetected() ? "HIGH" : "LOW",
                    o.recommendationTitle(), o.recommendationText(), 0.0, o.occupiedProbability());
        } else {
            occPenalty = 6.0;
            anomalies.add("OCCUPANCY_AGENT unavailable: " + bundle.occupancy().errorMessage());
        }

        double secPenalty = 0.0;
        if (bundle.security().succeeded() && bundle.security().payload() != null) {
            SecurityAnalyzeResp s = bundle.security().payload();
            if (s.unusualAccessDetected()) {
                secPenalty = Math.min(20.0, s.anomalyScore() * 20.0);
                anomalies.add("SECURITY: Unusual access event in " + s.zoneName() + " (" + s.severity() + ")");
                alertsRaised += triggerAlertAndEmail(facility, "SECURITY", s.severity(),
                        "Unusual Access Event: " + s.zoneName(),
                        "Risk factors: " + String.join(", ", s.riskFactors()), emailStatuses);
            }
            addRec(priorityRecs, execLogs.get("SECURITY_AGENT"), facility, "SECURITY_AGENT",
                    "ACCESS_SECURITY", s.severity(), s.recommendationTitle(), s.recommendationText(), 0.0, s.anomalyScore());
        } else {
            secPenalty = 8.0;
            anomalies.add("SECURITY_AGENT unavailable: " + bundle.security().errorMessage());
        }

        double costPenalty = 0.0;
        if (bundle.cost().succeeded() && bundle.cost().payload() != null) {
            CostAnalyzeResp c = bundle.cost().payload();
            if (c.budgetViolationDetected()) {
                double ratio = Math.min(1.0, Math.max(0.2, c.budgetVarianceUsd() / Math.max(c.budgetThresholdUsd(), 1.0)));
                costPenalty = Math.min(15.0, 8.0 + ratio * 15.0);
                anomalies.add(String.format("COST: Budget threshold exceeded ($%.2f > $%.2f)",
                        c.actualTotalCostUsd(), c.budgetThresholdUsd()));
                alertsRaised += triggerAlertAndEmail(facility, "COST", c.priority(),
                        "Budget Threshold Violation: " + facility.getName(),
                        c.recommendationText(), emailStatuses);
            }
            addRec(priorityRecs, execLogs.get("COST_AGENT"), facility, "COST_AGENT",
                    "BUDGET_OPTIMIZATION", c.priority(), c.recommendationTitle(), c.recommendationText(),
                    c.estimatedSavingsUsd(), 0.86);
        } else {
            costPenalty = 6.0;
            anomalies.add("COST_AGENT unavailable: " + bundle.cost().errorMessage());
        }

        // 2. Overlapping Operational Issue Detection (Cross-Agent Correlation)
        boolean energyIssue = bundle.energy().succeeded() && (bundle.energy().payload().anomalyDetected() || bundle.energy().payload().wastageDetected());
        boolean maintIssue = bundle.maintenance().succeeded() && List.of("HIGH", "CRITICAL").contains(bundle.maintenance().payload().riskLevel());
        boolean occCrowded = bundle.occupancy().succeeded() && bundle.occupancy().payload().overcrowdingDetected();
        boolean secAnomaly = bundle.security().succeeded() && bundle.security().payload().unusualAccessDetected();
        boolean costOverrun = bundle.cost().succeeded() && bundle.cost().payload().budgetViolationDetected();

        if (energyIssue && maintIssue) {
            overlaps.add("ENERGY_MAINTENANCE_OVERLAP: Abnormal power usage correlates with high failure risk on "
                    + bundle.maintenance().payload().assetTag() + ".");
        }
        if (secAnomaly && energyIssue) {
            overlaps.add("SECURITY_ENERGY_OVERLAP: Unusual access event overlaps with abnormal energy draw in the facility.");
        }
        if (occCrowded && energyIssue) {
            overlaps.add("OCCUPANCY_ENERGY_OVERLAP: Zone overcrowding coincides with elevated HVAC/electricity demand.");
        }
        if (maintIssue && costOverrun) {
            overlaps.add("MAINTENANCE_COST_OVERLAP: Degraded equipment efficiency is compounding operational budget overrun.");
        }

        if (!overlaps.isEmpty()) {
            alertsRaised += triggerAlertAndEmail(facility, "INTELLIGENCE_ENGINE", "HIGH",
                    "Overlapping Operational Issues: " + facility.getName(),
                    String.join(" | ", overlaps), emailStatuses);
        }

        double overlapPenalty = overlaps.size() * 5.0;
        double rawScore = 100.0 - energyPenalty - maintPenalty - occPenalty - secPenalty - costPenalty - overlapPenalty;
        double healthScore = Math.round(Math.max(0.0, Math.min(100.0, rawScore)) * 10.0) / 10.0;

        // Sort recommendations by priority (CRITICAL > HIGH > MEDIUM > LOW)
        Map<String, Integer> rank = Map.of("CRITICAL", 0, "HIGH", 1, "MEDIUM", 2, "LOW", 3);
        priorityRecs.sort(Comparator.comparingInt(r -> rank.getOrDefault(String.valueOf(r.get("priority")), 4)));

        Map<String, Object> scoreBreakdown = Map.of(
                "facilityHealthScore", healthScore,
                "formula", HEALTH_FORMULA_DOC,
                "energyPenalty", Math.round(energyPenalty * 10.0) / 10.0,
                "maintenancePenalty", Math.round(maintPenalty * 10.0) / 10.0,
                "occupancyPenalty", Math.round(occPenalty * 10.0) / 10.0,
                "securityPenalty", Math.round(secPenalty * 10.0) / 10.0,
                "costPenalty", Math.round(costPenalty * 10.0) / 10.0,
                "overlapPenalty", overlapPenalty
        );

        return Map.of(
                "facilityId", facility.getId(),
                "facilityName", facility.getName(),
                "evaluatedAt", Instant.now(),
                "facilityHealthScore", healthScore,
                "scoreBreakdown", scoreBreakdown,
                "anomaliesIdentified", anomalies,
                "overlappingIssues", overlaps,
                "prioritizedRecommendations", priorityRecs,
                "alertsTriggered", alertsRaised,
                "emailNotifications", emailStatuses
        );
    }

    private int triggerAlertAndEmail(
            Facility facility, String agent, String severity, String title, String message, List<String> emailStatuses) {
        var opt = alertService.raiseAgentAlert(facility, null, agent, severity, title, message);
        if (opt.isPresent()) {
            Alert alert = opt.get();
            if ("HIGH".equals(severity) || "CRITICAL".equals(severity)) {
                emailStatuses.add(emailService.notifyIfEligible(alert));
            }
            return 1;
        }
        return 0;
    }

    private void addRec(
            List<Map<String, Object>> out, AgentExecutionLog logEntry, Facility facility,
            String agentName, String category, String priority, String title, String text,
            double savingsUsd, double confidence) {
        String normalizedPriority = switch (priority.toUpperCase()) {
            case "URGENT", "CRITICAL" -> "CRITICAL";
            case "HIGH" -> "HIGH";
            case "MEDIUM" -> "MEDIUM";
            default -> "LOW";
        };
        if (logEntry != null) {
            recommendationRepository.save(new AgentRecommendation(
                    UUID.randomUUID(), logEntry, facility, null, agentName, category,
                    normalizedPriority, "PENDING", title, text, Math.max(0.0, savingsUsd),
                    Math.max(0.0, Math.min(1.0, confidence))
            ));
        }
        out.add(Map.of(
                "agentName", agentName,
                "category", category,
                "priority", normalizedPriority,
                "title", title,
                "description", text,
                "estimatedSavingsUsd", savingsUsd
        ));
    }
}
