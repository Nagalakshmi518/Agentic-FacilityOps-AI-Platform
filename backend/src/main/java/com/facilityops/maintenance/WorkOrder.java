package com.facilityops.maintenance;

import com.facilityops.auth.User;
import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import com.facilityops.governance.Alert;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_orders")
public class WorkOrder extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to")
    private User assignedTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alert_id")
    private Alert alert;

    @Column(name = "work_order_number", nullable = false, unique = true, length = 40)
    private String workOrderNumber;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 24)
    private String priority;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(name = "estimated_cost_usd")
    private Double estimatedCostUsd;

    @Column(name = "due_date")
    private Instant dueDate;

    @Column(name = "completed_at")
    private Instant completedAt;

    public WorkOrder() {}

    public WorkOrder(UUID id, Facility facility, Asset asset, Alert alert, String workOrderNumber, String title,
                     String description, String priority, String status, String source, Double estimatedCostUsd, Instant dueDate) {
        this.id = id;
        this.facility = facility;
        this.asset = asset;
        this.alert = alert;
        this.workOrderNumber = workOrderNumber;
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.status = status;
        this.source = source;
        this.estimatedCostUsd = estimatedCostUsd;
        this.dueDate = dueDate;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public String getWorkOrderNumber() { return workOrderNumber; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getPriority() { return priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSource() { return source; }
    public Double getEstimatedCostUsd() { return estimatedCostUsd; }
    public Instant getDueDate() { return dueDate; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
