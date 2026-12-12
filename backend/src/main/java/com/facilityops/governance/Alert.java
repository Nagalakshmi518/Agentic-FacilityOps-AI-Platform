package com.facilityops.governance;

import com.facilityops.auth.User;
import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "alerts")
public class Alert extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id")
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "acknowledged_by")
    private User acknowledgedBy;

    @Column(name = "source_agent", nullable = false, length = 32)
    private String sourceAgent;

    @Column(nullable = false, length = 24)
    private String severity;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "triggered_at", nullable = false)
    private Instant triggeredAt = Instant.now();

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public Alert() {}

    public Alert(UUID id, Facility facility, Asset asset, String sourceAgent, String severity, String status,
                 String title, String message, Instant triggeredAt) {
        this.id = id;
        this.facility = facility;
        this.asset = asset;
        this.sourceAgent = sourceAgent;
        this.severity = severity;
        this.status = status;
        this.title = title;
        this.message = message;
        this.triggeredAt = triggeredAt != null ? triggeredAt : Instant.now();
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public User getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(User acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }
    public String getSourceAgent() { return sourceAgent; }
    public String getSeverity() { return severity; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Instant getTriggeredAt() { return triggeredAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
