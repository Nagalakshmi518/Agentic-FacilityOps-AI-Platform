package com.facilityops.cost;

import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "cost_reports")
public class CostReport extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "report_period_start", nullable = false)
    private LocalDate reportPeriodStart;

    @Column(name = "report_period_end", nullable = false)
    private LocalDate reportPeriodEnd;

    @Column(name = "period_type", nullable = false, length = 24)
    private String periodType;

    @Column(name = "electricity_kwh", nullable = false)
    private double electricityKwh;

    @Column(name = "electricity_cost_usd", nullable = false)
    private double electricityCostUsd;

    @Column(name = "water_m3", nullable = false)
    private double waterM3;

    @Column(name = "water_cost_usd", nullable = false)
    private double waterCostUsd;

    @Column(name = "maintenance_cost_usd", nullable = false)
    private double maintenanceCostUsd;

    @Column(name = "operational_cost_usd", nullable = false)
    private double operationalCostUsd;

    @Column(name = "total_cost_usd", nullable = false)
    private double totalCostUsd;

    @Column(name = "projected_savings_usd", nullable = false)
    private double projectedSavingsUsd;

    @Column(name = "tariff_tier", nullable = false, length = 24)
    private String tariffTier;

    @Column(name = "data_source", nullable = false, length = 32)
    private String dataSource;

    public CostReport() {}

    public CostReport(UUID id, Facility facility, LocalDate reportPeriodStart, LocalDate reportPeriodEnd, String periodType,
                      double electricityKwh, double electricityCostUsd, double waterM3, double waterCostUsd,
                      double maintenanceCostUsd, double operationalCostUsd, double totalCostUsd,
                      double projectedSavingsUsd, String tariffTier, String dataSource) {
        this.id = id;
        this.facility = facility;
        this.reportPeriodStart = reportPeriodStart;
        this.reportPeriodEnd = reportPeriodEnd;
        this.periodType = periodType;
        this.electricityKwh = electricityKwh;
        this.electricityCostUsd = electricityCostUsd;
        this.waterM3 = waterM3;
        this.waterCostUsd = waterCostUsd;
        this.maintenanceCostUsd = maintenanceCostUsd;
        this.operationalCostUsd = operationalCostUsd;
        this.totalCostUsd = totalCostUsd;
        this.projectedSavingsUsd = projectedSavingsUsd;
        this.tariffTier = tariffTier;
        this.dataSource = dataSource;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public LocalDate getReportPeriodStart() { return reportPeriodStart; }
    public LocalDate getReportPeriodEnd() { return reportPeriodEnd; }
    public String getPeriodType() { return periodType; }
    public double getElectricityKwh() { return electricityKwh; }
    public double getElectricityCostUsd() { return electricityCostUsd; }
    public double getWaterM3() { return waterM3; }
    public double getWaterCostUsd() { return waterCostUsd; }
    public double getMaintenanceCostUsd() { return maintenanceCostUsd; }
    public double getOperationalCostUsd() { return operationalCostUsd; }
    public double getTotalCostUsd() { return totalCostUsd; }
    public double getProjectedSavingsUsd() { return projectedSavingsUsd; }
    public String getTariffTier() { return tariffTier; }
    public String getDataSource() { return dataSource; }
}
