package com.facilityops.energy;

import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "energy_usage")
public class EnergyUsage extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id")
    private Asset asset;

    @Column(name = "zone_name", nullable = false, length = 100)
    private String zoneName;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "consumption_kwh", nullable = false)
    private double consumptionKwh;

    @Column(name = "predicted_kwh")
    private Double predictedKwh;

    @Column(name = "peak_demand_kw", nullable = false)
    private double peakDemandKw;

    @Column(name = "power_factor")
    private Double powerFactor;

    @Column(name = "outdoor_temp_c")
    private Double outdoorTempC;

    @Column(name = "water_m3", nullable = false)
    private double waterM3;

    @Column(name = "hvac_kwh")
    private Double hvacKwh;

    @Column(name = "anomaly_detected", nullable = false)
    private boolean anomalyDetected;

    @Column(name = "data_source", nullable = false, length = 32)
    private String dataSource;

    public EnergyUsage() {}

    public EnergyUsage(UUID id, Facility facility, Asset asset, String zoneName, Instant recordedAt,
                       double consumptionKwh, Double predictedKwh, double peakDemandKw, Double powerFactor,
                       Double outdoorTempC, double waterM3, Double hvacKwh, boolean anomalyDetected, String dataSource) {
        this.id = id;
        this.facility = facility;
        this.asset = asset;
        this.zoneName = zoneName;
        this.recordedAt = recordedAt;
        this.consumptionKwh = consumptionKwh;
        this.predictedKwh = predictedKwh;
        this.peakDemandKw = peakDemandKw;
        this.powerFactor = powerFactor;
        this.outdoorTempC = outdoorTempC;
        this.waterM3 = waterM3;
        this.hvacKwh = hvacKwh;
        this.anomalyDetected = anomalyDetected;
        this.dataSource = dataSource;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public String getZoneName() { return zoneName; }
    public Instant getRecordedAt() { return recordedAt; }
    public double getConsumptionKwh() { return consumptionKwh; }
    public Double getPredictedKwh() { return predictedKwh; }
    public void setPredictedKwh(Double predictedKwh) { this.predictedKwh = predictedKwh; }
    public double getPeakDemandKw() { return peakDemandKw; }
    public Double getPowerFactor() { return powerFactor; }
    public Double getOutdoorTempC() { return outdoorTempC; }
    public double getWaterM3() { return waterM3; }
    public Double getHvacKwh() { return hvacKwh; }
    public boolean isAnomalyDetected() { return anomalyDetected; }
    public void setAnomalyDetected(boolean anomalyDetected) { this.anomalyDetected = anomalyDetected; }
    public String getDataSource() { return dataSource; }
}
