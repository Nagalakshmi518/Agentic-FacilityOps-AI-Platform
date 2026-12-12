package com.facilityops.governance;

import com.facilityops.common.exception.ApiException;
import com.facilityops.cost.CostReport;
import com.facilityops.cost.CostReportRepository;
import com.facilityops.energy.EnergyUsage;
import com.facilityops.energy.EnergyUsageRepository;
import com.facilityops.facility.AssetRepository;
import com.facilityops.facility.Facility;
import com.facilityops.facility.FacilityRepository;
import com.facilityops.maintenance.MaintenanceRecord;
import com.facilityops.maintenance.MaintenanceRecordRepository;
import com.facilityops.maintenance.WorkOrder;
import com.facilityops.maintenance.WorkOrderRepository;
import com.facilityops.occupancy.OccupancyRecord;
import com.facilityops.occupancy.OccupancyRecordRepository;
import com.facilityops.securityevents.SecurityEvent;
import com.facilityops.securityevents.SecurityEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReportService {

    public enum ReportType {
        ENERGY, MAINTENANCE, OCCUPANCY, SECURITY, COST, INTELLIGENCE
    }

    public record FacilitySummaryDto(
            long totalFacilities, long totalAssets, long energyReadingsCount,
            double totalElectricityKwh, double totalWaterM3, long energyAnomaliesDetected,
            long occupancyRecordsCount, long securityEventsCount, long costReportsCount,
            long openAlertsCount, long workOrdersCount
    ) {}

    public record DomainReportDto(
            String reportType,
            String title,
            Instant generatedAt,
            UUID facilityId,
            String facilityName,
            LocalDate startDate,
            LocalDate endDate,
            int recordCount,
            Map<String, Object> summary,
            List<String> columns,
            List<List<String>> rows
    ) {}

    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;
    private final EnergyUsageRepository energyRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final WorkOrderRepository workOrderRepository;
    private final OccupancyRecordRepository occupancyRepository;
    private final SecurityEventRepository securityRepository;
    private final CostReportRepository costRepository;
    private final AlertRepository alertRepository;
    private final AgentExecutionLogRepository logRepository;
    private final AgentRecommendationRepository recommendationRepository;

    public ReportService(
            FacilityRepository facilityRepository,
            AssetRepository assetRepository,
            EnergyUsageRepository energyRepository,
            MaintenanceRecordRepository maintenanceRepository,
            WorkOrderRepository workOrderRepository,
            OccupancyRecordRepository occupancyRepository,
            SecurityEventRepository securityRepository,
            CostReportRepository costRepository,
            AlertRepository alertRepository,
            AgentExecutionLogRepository logRepository,
            AgentRecommendationRepository recommendationRepository) {
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
        this.energyRepository = energyRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.workOrderRepository = workOrderRepository;
        this.occupancyRepository = occupancyRepository;
        this.securityRepository = securityRepository;
        this.costRepository = costRepository;
        this.alertRepository = alertRepository;
        this.logRepository = logRepository;
        this.recommendationRepository = recommendationRepository;
    }

    public FacilitySummaryDto buildFacilitySummary(UUID facilityId, LocalDate startDate, LocalDate endDate) {
        Instant from = toStartInstant(startDate);
        Instant to = toEndInstant(endDate);

        List<EnergyUsage> energy = filterEnergy(facilityId, from, to);
        double totalKwh = round2(energy.stream().mapToDouble(EnergyUsage::getConsumptionKwh).sum());
        double totalWater = round2(energy.stream().mapToDouble(EnergyUsage::getWaterM3).sum());
        long anomalies = energy.stream().filter(EnergyUsage::isAnomalyDetected).count();

        long facilitiesCount = facilityId != null ? (facilityRepository.existsById(facilityId) ? 1 : 0) : facilityRepository.count();
        long assetsCount = facilityId != null
                ? assetRepository.findAll().stream().filter(a -> facilityId.equals(a.getFacility().getId())).count()
                : assetRepository.count();

        long occCount = filterOccupancy(facilityId, from, to).size();
        long secCount = filterSecurity(facilityId, from, to).size();
        long costCount = filterCost(facilityId, startDate, endDate).size();
        long openAlerts = alertRepository.findAll().stream()
                .filter(a -> facilityId == null || facilityId.equals(a.getFacility().getId()))
                .filter(a -> inInstantRange(a.getTriggeredAt(), from, to))
                .filter(a -> "OPEN".equals(a.getStatus()) || "ACKNOWLEDGED".equals(a.getStatus()))
                .count();
        long woCount = workOrderRepository.findAll().stream()
                .filter(w -> facilityId == null || facilityId.equals(w.getFacility().getId()))
                .count();

        return new FacilitySummaryDto(
                facilitiesCount, assetsCount, energy.size(), totalKwh, totalWater, anomalies,
                occCount, secCount, costCount, openAlerts, woCount
        );
    }

    public DomainReportDto buildDomainReport(String rawType, UUID facilityId, LocalDate startDate, LocalDate endDate) {
        ReportType type = parseType(rawType);
        Instant from = toStartInstant(startDate);
        Instant to = toEndInstant(endDate);
        String facilityLabel = facilityId == null
                ? "All Facilities"
                : facilityRepository.findById(facilityId).map(Facility::getName).orElse(facilityId.toString());

        Map<String, Object> summary = new LinkedHashMap<>();
        List<String> columns;
        List<List<String>> rows = new ArrayList<>();
        String title;

        switch (type) {
            case ENERGY -> {
                title = "Energy Consumption & Wastage Report";
                List<EnergyUsage> items = filterEnergy(facilityId, from, to);
                double kwh = items.stream().mapToDouble(EnergyUsage::getConsumptionKwh).sum();
                double water = items.stream().mapToDouble(EnergyUsage::getWaterM3).sum();
                double hvac = items.stream().mapToDouble(e -> e.getHvacKwh() != null ? e.getHvacKwh() : 0.0).sum();
                long anomalies = items.stream().filter(EnergyUsage::isAnomalyDetected).count();
                summary.put("readingsCount", items.size());
                summary.put("totalElectricityKwh", round2(kwh));
                summary.put("totalWaterM3", round2(water));
                summary.put("totalHvacKwh", round2(hvac));
                summary.put("anomaliesDetected", anomalies);
                columns = List.of("Facility", "Zone", "RecordedAt", "ConsumptionKwh", "PredictedKwh", "WaterM3", "HvacKwh", "Anomaly", "Source");
                for (EnergyUsage e : items) {
                    rows.add(List.of(
                            e.getFacility().getName(), e.getZoneName(), String.valueOf(e.getRecordedAt()),
                            fmt(e.getConsumptionKwh()), e.getPredictedKwh() != null ? fmt(e.getPredictedKwh()) : "",
                            fmt(e.getWaterM3()), e.getHvacKwh() != null ? fmt(e.getHvacKwh()) : "",
                            String.valueOf(e.isAnomalyDetected()), e.getDataSource()
                    ));
                }
            }
            case MAINTENANCE -> {
                title = "Predictive Maintenance & Asset Health Report";
                List<MaintenanceRecord> items = filterMaintenance(facilityId, from, to);
                List<WorkOrder> workOrders = workOrderRepository.findAll(Sort.by("createdAt").descending()).stream()
                        .filter(w -> facilityId == null || facilityId.equals(w.getFacility().getId()))
                        .toList();
                long highRisk = items.stream().filter(m -> "HIGH".equals(m.getRiskLevel()) || "CRITICAL".equals(m.getRiskLevel())).count();
                double avgHealth = items.stream().filter(m -> m.getRuleHealthScore() != null)
                        .mapToDouble(MaintenanceRecord::getRuleHealthScore).average().orElse(0.0);
                summary.put("inspectionsCount", items.size());
                summary.put("highOrCriticalCount", highRisk);
                summary.put("averageHealthScore", round2(avgHealth));
                summary.put("openWorkOrders", workOrders.stream().filter(w -> !"COMPLETED".equals(w.getStatus()) && !"CANCELLED".equals(w.getStatus())).count());
                columns = List.of("Facility", "AssetTag", "Type", "RecordedAt", "TempC", "VibrationMmS", "HealthScore", "FailureProb", "RiskLevel", "RulHours");
                for (MaintenanceRecord m : items) {
                    rows.add(List.of(
                            m.getFacility().getName(), m.getAsset().getAssetTag(), m.getMaintenanceType(),
                            String.valueOf(m.getRecordedAt()), fmt(m.getTemperatureC()), fmt(m.getVibrationMmS()),
                            m.getRuleHealthScore() != null ? fmt(m.getRuleHealthScore()) : "",
                            m.getFailureProbability() != null ? fmt(m.getFailureProbability()) : "",
                            m.getRiskLevel(), m.getEstimatedRulHours() != null ? fmt(m.getEstimatedRulHours()) : ""
                    ));
                }
            }
            case OCCUPANCY -> {
                title = "Occupancy & Space Utilization Report";
                List<OccupancyRecord> items = filterOccupancy(facilityId, from, to);
                double avgUtil = items.stream().mapToDouble(OccupancyRecord::getUtilizationPct).average().orElse(0.0);
                double avgCo2 = items.stream().filter(o -> o.getCo2Ppm() != null).mapToDouble(OccupancyRecord::getCo2Ppm).average().orElse(0.0);
                long overcrowded = items.stream().filter(o -> o.getUtilizationPct() >= 85.0).count();
                summary.put("recordsCount", items.size());
                summary.put("averageUtilizationPct", round2(avgUtil));
                summary.put("averageCo2Ppm", round2(avgCo2));
                summary.put("overcrowdedZonesCount", overcrowded);
                columns = List.of("Facility", "Zone", "RecordedAt", "Occupied", "Capacity", "UtilizationPct", "Co2Ppm", "TempC", "LightLux", "Source");
                for (OccupancyRecord o : items) {
                    rows.add(List.of(
                            o.getFacility().getName(), o.getZoneName(), String.valueOf(o.getRecordedAt()),
                            String.valueOf(o.getOccupiedCount()), String.valueOf(o.getCapacity()), fmt(o.getUtilizationPct()),
                            o.getCo2Ppm() != null ? fmt(o.getCo2Ppm()) : "",
                            o.getTemperatureC() != null ? fmt(o.getTemperatureC()) : "",
                            o.getLightLux() != null ? fmt(o.getLightLux()) : "", o.getDataSource()
                    ));
                }
            }
            case SECURITY -> {
                title = "Security Access & Anomaly Report";
                List<SecurityEvent> items = filterSecurity(facilityId, from, to);
                long highCritical = items.stream().filter(s -> "HIGH".equals(s.getSeverity()) || "CRITICAL".equals(s.getSeverity())).count();
                long afterHours = items.stream().filter(SecurityEvent::isAfterHours).count();
                long forced = items.stream().filter(s -> "DOOR_FORCED".equals(s.getEventType())).count();
                summary.put("eventsCount", items.size());
                summary.put("highOrCriticalEvents", highCritical);
                summary.put("afterHoursEvents", afterHours);
                summary.put("doorForcedEvents", forced);
                columns = List.of("Facility", "Zone", "EventTime", "BadgeId", "EventType", "AfterHours", "DoorHeldSec", "AnomalyScore", "Severity");
                for (SecurityEvent s : items) {
                    rows.add(List.of(
                            s.getFacility().getName(), s.getZoneName(), String.valueOf(s.getEventTime()),
                            s.getBadgeId() != null ? s.getBadgeId() : "UNKNOWN", s.getEventType(),
                            String.valueOf(s.isAfterHours()), fmt(s.getDoorHeldSeconds()),
                            s.getAnomalyScore() != null ? fmt(s.getAnomalyScore()) : "", s.getSeverity()
                    ));
                }
            }
            case COST -> {
                title = "Cost Optimization & OPEX Report";
                List<CostReport> items = filterCost(facilityId, startDate, endDate);
                double totalOpex = items.stream().mapToDouble(CostReport::getTotalCostUsd).sum();
                double totalSavings = items.stream().mapToDouble(CostReport::getProjectedSavingsUsd).sum();
                double elecCost = items.stream().mapToDouble(CostReport::getElectricityCostUsd).sum();
                summary.put("reportsCount", items.size());
                summary.put("totalOpexUsd", round2(totalOpex));
                summary.put("totalElectricityCostUsd", round2(elecCost));
                summary.put("projectedSavingsUsd", round2(totalSavings));
                columns = List.of("Facility", "PeriodStart", "PeriodEnd", "Type", "Tariff", "ElectricityKwh", "ElectricityUsd", "WaterUsd", "MaintUsd", "TotalUsd", "SavingsUsd");
                for (CostReport c : items) {
                    rows.add(List.of(
                            c.getFacility().getName(), String.valueOf(c.getReportPeriodStart()), String.valueOf(c.getReportPeriodEnd()),
                            c.getPeriodType(), c.getTariffTier(), fmt(c.getElectricityKwh()), fmt(c.getElectricityCostUsd()),
                            fmt(c.getWaterCostUsd()), fmt(c.getMaintenanceCostUsd()), fmt(c.getTotalCostUsd()), fmt(c.getProjectedSavingsUsd())
                    ));
                }
            }
            case INTELLIGENCE -> {
                title = "Executive Facility Intelligence Report";
                List<AgentExecutionLog> logs = logRepository.findAll(PageRequest.of(0, 100, Sort.by("executedAt").descending())).getContent()
                        .stream()
                        .filter(l -> facilityId == null || facilityId.equals(l.getFacility().getId()))
                        .filter(l -> inInstantRange(l.getExecutedAt(), from, to))
                        .toList();
                List<Alert> alerts = alertRepository.findAll(Sort.by("triggeredAt").descending()).stream()
                        .filter(a -> facilityId == null || facilityId.equals(a.getFacility().getId()))
                        .filter(a -> inInstantRange(a.getTriggeredAt(), from, to))
                        .toList();
                List<AgentRecommendation> recs = recommendationRepository.findAll(Sort.by("createdAt").descending()).stream()
                        .filter(r -> facilityId == null || facilityId.equals(r.getFacility().getId()))
                        .filter(r -> inInstantRange(r.getCreatedAt(), from, to))
                        .toList();
                double estSavings = recs.stream().mapToDouble(AgentRecommendation::getEstimatedSavingsUsd).sum();
                summary.put("executionLogsCount", logs.size());
                summary.put("completedAgents", logs.stream().filter(l -> "COMPLETED".equals(l.getExecutionStatus())).count());
                summary.put("failedAgents", logs.stream().filter(l -> "FAILED".equals(l.getExecutionStatus())).count());
                summary.put("alertsTriggeredInRange", alerts.size());
                summary.put("recommendationsCount", recs.size());
                summary.put("estimatedSavingsUsd", round2(estSavings));
                columns = List.of("Facility", "Agent", "Status", "RecordsProcessed", "Recommendations", "Alerts", "DurationMs", "ExecutedAt", "Summary");
                for (AgentExecutionLog l : logs) {
                    rows.add(List.of(
                            l.getFacility().getName(), l.getAgentName(), l.getExecutionStatus(),
                            String.valueOf(l.getInputRecordsProcessed()), String.valueOf(l.getRecommendationsGenerated()),
                            String.valueOf(l.getAlertsTriggered()), String.valueOf(l.getDurationMs()),
                            String.valueOf(l.getExecutedAt()), l.getSummary() != null ? l.getSummary() : ""
                    ));
                }
            }
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_TYPE", "Unsupported report type");
        }

        return new DomainReportDto(
                type.name(), title, Instant.now(), facilityId, facilityLabel,
                startDate, endDate, rows.size(), summary, columns, rows
        );
    }

    public String exportCsv(String rawType, UUID facilityId, LocalDate startDate, LocalDate endDate) {
        DomainReportDto report = buildDomainReport(rawType, facilityId, startDate, endDate);
        StringBuilder sb = new StringBuilder();
        sb.append(csvRow(report.columns())).append('\n');
        for (List<String> row : report.rows()) {
            sb.append(csvRow(row)).append('\n');
        }
        return sb.toString();
    }

    public byte[] exportPdf(String rawType, UUID facilityId, LocalDate startDate, LocalDate endDate) {
        DomainReportDto report = buildDomainReport(rawType, facilityId, startDate, endDate);
        PdfReportBuilder pdf = new PdfReportBuilder()
                .addTitle(report.title())
                .addSubtitle("Facility Filter: " + report.facilityName()
                        + " | Date Range: " + (startDate != null ? startDate : "ALL") + " to " + (endDate != null ? endDate : "ALL"))
                .addSubtitle("Generated At (UTC): " + report.generatedAt() + " | Records: " + report.recordCount())
                .addSectionHeader("Executive KPI Summary");

        for (Map.Entry<String, Object> entry : report.summary().entrySet()) {
            pdf.addKeyValue(entry.getKey(), String.valueOf(entry.getValue()));
        }

        pdf.addSectionHeader("Detailed Records");
        if (report.rows().isEmpty()) {
            pdf.addSubtitle("No records matched the selected facility and date range.");
        } else {
            pdf.addTableRow(String.join(" | ", report.columns()), true);
            int limit = Math.min(report.rows().size(), 150);
            for (int i = 0; i < limit; i++) {
                pdf.addTableRow(String.join(" | ", report.rows().get(i)), false);
            }
            if (report.rows().size() > limit) {
                pdf.addSubtitle("... truncated after " + limit + " rows (export CSV for complete dataset).");
            }
        }
        return pdf.build();
    }

    private ReportType parseType(String rawType) {
        try {
            return ReportType.valueOf((rawType == null || rawType.isBlank() ? "ENERGY" : rawType.trim()).toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_TYPE",
                    "Invalid reportType '" + rawType + "'. Allowed: ENERGY, MAINTENANCE, OCCUPANCY, SECURITY, COST, INTELLIGENCE");
        }
    }

    private List<EnergyUsage> filterEnergy(UUID facilityId, Instant from, Instant to) {
        return energyRepository.findAll(Sort.by("recordedAt").descending()).stream()
                .filter(e -> facilityId == null || facilityId.equals(e.getFacility().getId()))
                .filter(e -> inInstantRange(e.getRecordedAt(), from, to))
                .limit(200)
                .toList();
    }

    private List<MaintenanceRecord> filterMaintenance(UUID facilityId, Instant from, Instant to) {
        return maintenanceRepository.findAll(Sort.by("recordedAt").descending()).stream()
                .filter(m -> facilityId == null || facilityId.equals(m.getFacility().getId()))
                .filter(m -> inInstantRange(m.getRecordedAt(), from, to))
                .limit(200)
                .toList();
    }

    private List<OccupancyRecord> filterOccupancy(UUID facilityId, Instant from, Instant to) {
        return occupancyRepository.findAll(Sort.by("recordedAt").descending()).stream()
                .filter(o -> facilityId == null || facilityId.equals(o.getFacility().getId()))
                .filter(o -> inInstantRange(o.getRecordedAt(), from, to))
                .limit(200)
                .toList();
    }

    private List<SecurityEvent> filterSecurity(UUID facilityId, Instant from, Instant to) {
        return securityRepository.findAll(Sort.by("eventTime").descending()).stream()
                .filter(s -> facilityId == null || facilityId.equals(s.getFacility().getId()))
                .filter(s -> inInstantRange(s.getEventTime(), from, to))
                .limit(200)
                .toList();
    }

    private List<CostReport> filterCost(UUID facilityId, LocalDate startDate, LocalDate endDate) {
        return costRepository.findAll(Sort.by("reportPeriodStart").descending()).stream()
                .filter(c -> facilityId == null || facilityId.equals(c.getFacility().getId()))
                .filter(c -> startDate == null || !c.getReportPeriodStart().isBefore(startDate))
                .filter(c -> endDate == null || !c.getReportPeriodEnd().isAfter(endDate))
                .limit(200)
                .toList();
    }

    private static Instant toStartInstant(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static Instant toEndInstant(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1);
    }

    private static boolean inInstantRange(Instant ts, Instant from, Instant to) {
        if (ts == null) return false;
        if (from != null && ts.isBefore(from)) return false;
        if (to != null && ts.isAfter(to)) return false;
        return true;
    }

    private static String csvRow(List<String> values) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) row.append(',');
            String v = values.get(i) == null ? "" : values.get(i);
            row.append('"').append(v.replace("\"", "\"\"")).append('"');
        }
        return row.toString();
    }

    private static String fmt(double val) {
        return String.format(Locale.US, "%.2f", val);
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
