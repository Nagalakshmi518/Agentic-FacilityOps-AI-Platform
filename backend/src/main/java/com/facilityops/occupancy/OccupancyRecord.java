package com.facilityops.occupancy;

import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "occupancy_records")
public class OccupancyRecord extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "zone_name", nullable = false, length = 100)
    private String zoneName;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "occupied_count", nullable = false)
    private int occupiedCount;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "utilization_pct", nullable = false)
    private double utilizationPct;

    @Column(name = "co2_ppm")
    private Double co2Ppm;

    @Column(name = "temperature_c")
    private Double temperatureC;

    @Column(name = "humidity_pct")
    private Double humidityPct;

    @Column(name = "light_lux")
    private Double lightLux;

    @Column(name = "predicted_occupied_count")
    private Integer predictedOccupiedCount;

    @Column(name = "data_source", nullable = false, length = 32)
    private String dataSource;

    public OccupancyRecord() {}

    public OccupancyRecord(UUID id, Facility facility, String zoneName, Instant recordedAt, int occupiedCount, int capacity,
                           double utilizationPct, Double co2Ppm, Double temperatureC, Double humidityPct, Double lightLux,
                           Integer predictedOccupiedCount, String dataSource) {
        this.id = id;
        this.facility = facility;
        this.zoneName = zoneName;
        this.recordedAt = recordedAt;
        this.occupiedCount = occupiedCount;
        this.capacity = capacity;
        this.utilizationPct = utilizationPct;
        this.co2Ppm = co2Ppm;
        this.temperatureC = temperatureC;
        this.humidityPct = humidityPct;
        this.lightLux = lightLux;
        this.predictedOccupiedCount = predictedOccupiedCount;
        this.dataSource = dataSource;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getZoneName() { return zoneName; }
    public Instant getRecordedAt() { return recordedAt; }
    public int getOccupiedCount() { return occupiedCount; }
    public int getCapacity() { return capacity; }
    public double getUtilizationPct() { return utilizationPct; }
    public Double getCo2Ppm() { return co2Ppm; }
    public Double getTemperatureC() { return temperatureC; }
    public Double getHumidityPct() { return humidityPct; }
    public Double getLightLux() { return lightLux; }
    public Integer getPredictedOccupiedCount() { return predictedOccupiedCount; }
    public String getDataSource() { return dataSource; }
}
