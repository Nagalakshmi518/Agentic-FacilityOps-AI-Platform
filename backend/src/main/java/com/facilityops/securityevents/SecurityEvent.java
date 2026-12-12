package com.facilityops.securityevents;

import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_events")
public class SecurityEvent extends AuditableEntity {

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

    @Column(name = "event_time", nullable = false)
    private Instant eventTime;

    @Column(name = "badge_id", length = 64)
    private String badgeId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "after_hours", nullable = false)
    private boolean afterHours;

    @Column(name = "door_held_seconds", nullable = false)
    private double doorHeldSeconds;

    @Column(name = "anomaly_score")
    private Double anomalyScore;

    @Column(nullable = false, length = 24)
    private String severity;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "data_source", nullable = false, length = 32)
    private String dataSource;

    public SecurityEvent() {}

    public SecurityEvent(UUID id, Facility facility, Asset asset, String zoneName, Instant eventTime, String badgeId,
                         String eventType, boolean afterHours, double doorHeldSeconds, Double anomalyScore,
                         String severity, String description, String dataSource) {
        this.id = id;
        this.facility = facility;
        this.asset = asset;
        this.zoneName = zoneName;
        this.eventTime = eventTime;
        this.badgeId = badgeId;
        this.eventType = eventType;
        this.afterHours = afterHours;
        this.doorHeldSeconds = doorHeldSeconds;
        this.anomalyScore = anomalyScore;
        this.severity = severity;
        this.description = description;
        this.dataSource = dataSource;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public String getZoneName() { return zoneName; }
    public Instant getEventTime() { return eventTime; }
    public String getBadgeId() { return badgeId; }
    public String getEventType() { return eventType; }
    public boolean isAfterHours() { return afterHours; }
    public double getDoorHeldSeconds() { return doorHeldSeconds; }
    public Double getAnomalyScore() { return anomalyScore; }
    public String getSeverity() { return severity; }
    public String getDescription() { return description; }
    public String getDataSource() { return dataSource; }
}
