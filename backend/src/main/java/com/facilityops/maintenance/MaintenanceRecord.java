package com.facilityops.maintenance;

import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "maintenance_type", nullable = false, length = 32)
    private String maintenanceType;

    @Column(name = "vibration_mm_s", nullable = false)
    private double vibrationMmS;

    @Column(name = "air_temp_c")
    private Double airTempC;

    @Column(name = "temperature_c", nullable = false)
    private double temperatureC;

    @Column(name = "pressure_bar")
    private Double pressureBar;

    @Column(name = "rotational_speed_rpm")
    private Integer rotationalSpeedRpm;

    @Column(name = "torque_nm")
    private Double torqueNm;

    @Column(name = "tool_wear_min")
    private Integer toolWearMin;

    @Column(name = "runtime_hours", nullable = false)
    private double runtimeHours;

    @Column(name = "rule_health_score")
    private Double ruleHealthScore;

    @Column(name = "failure_probability")
    private Double failureProbability;

    @Column(name = "estimated_rul_hours")
    private Double estimatedRulHours;

    @Column(name = "risk_level", nullable = false, length = 24)
    private String riskLevel;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "data_source", nullable = false, length = 32)
    private String dataSource;

    public MaintenanceRecord() {}

    public MaintenanceRecord(UUID id, Facility facility, Asset asset, Instant recordedAt, String maintenanceType,
                             double vibrationMmS, Double airTempC, double temperatureC, Double pressureBar,
                             Integer rotationalSpeedRpm, Double torqueNm, Integer toolWearMin,
                             double runtimeHours, Double ruleHealthScore, Double failureProbability,
                             Double estimatedRulHours, String riskLevel, String notes, String dataSource) {
        this.id = id;
        this.facility = facility;
        this.asset = asset;
        this.recordedAt = recordedAt;
        this.maintenanceType = maintenanceType;
        this.vibrationMmS = vibrationMmS;
        this.airTempC = airTempC;
        this.temperatureC = temperatureC;
        this.pressureBar = pressureBar;
        this.rotationalSpeedRpm = rotationalSpeedRpm;
        this.torqueNm = torqueNm;
        this.toolWearMin = toolWearMin;
        this.runtimeHours = runtimeHours;
        this.ruleHealthScore = ruleHealthScore;
        this.failureProbability = failureProbability;
        this.estimatedRulHours = estimatedRulHours;
        this.riskLevel = riskLevel;
        this.notes = notes;
        this.dataSource = dataSource;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public Instant getRecordedAt() { return recordedAt; }
    public String getMaintenanceType() { return maintenanceType; }
    public double getVibrationMmS() { return vibrationMmS; }
    public Double getAirTempC() { return airTempC; }
    public double getTemperatureC() { return temperatureC; }
    public Double getPressureBar() { return pressureBar; }
    public Integer getRotationalSpeedRpm() { return rotationalSpeedRpm; }
    public Double getTorqueNm() { return torqueNm; }
    public Integer getToolWearMin() { return toolWearMin; }
    public double getRuntimeHours() { return runtimeHours; }
    public Double getRuleHealthScore() { return ruleHealthScore; }
    public Double getFailureProbability() { return failureProbability; }
    public Double getEstimatedRulHours() { return estimatedRulHours; }
    public String getRiskLevel() { return riskLevel; }
    public String getNotes() { return notes; }
    public String getDataSource() { return dataSource; }
}
