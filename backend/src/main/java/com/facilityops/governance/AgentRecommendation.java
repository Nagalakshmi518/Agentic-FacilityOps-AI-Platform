package com.facilityops.governance;

import com.facilityops.auth.User;
import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Asset;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_recommendations")
public class AgentRecommendation extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "execution_log_id", nullable = false)
    private AgentExecutionLog executionLog;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asset_id")
    private Asset asset;

    @Column(name = "agent_name", nullable = false, length = 40)
    private String agentName;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(nullable = false, length = 24)
    private String priority;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "recommendation_text", nullable = false, columnDefinition = "TEXT")
    private String recommendationText;

    @Column(name = "estimated_savings_usd", nullable = false)
    private double estimatedSavingsUsd;

    @Column(name = "confidence_score")
    private Double confidenceScore;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    public AgentRecommendation() {}

    public AgentRecommendation(UUID id, AgentExecutionLog executionLog, Facility facility, Asset asset,
                               String agentName, String category, String priority, String status,
                               String title, String recommendationText, double estimatedSavingsUsd, Double confidenceScore) {
        this.id = id;
        this.executionLog = executionLog;
        this.facility = facility;
        this.asset = asset;
        this.agentName = agentName;
        this.category = category;
        this.priority = priority;
        this.status = status;
        this.title = title;
        this.recommendationText = recommendationText;
        this.estimatedSavingsUsd = estimatedSavingsUsd;
        this.confidenceScore = confidenceScore;
    }

    public UUID getId() { return id; }
    public AgentExecutionLog getExecutionLog() { return executionLog; }
    public Facility getFacility() { return facility; }
    public Asset getAsset() { return asset; }
    public String getAgentName() { return agentName; }
    public String getCategory() { return category; }
    public String getPriority() { return priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTitle() { return title; }
    public String getRecommendationText() { return recommendationText; }
    public double getEstimatedSavingsUsd() { return estimatedSavingsUsd; }
    public Double getConfidenceScore() { return confidenceScore; }
    public User getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(User reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
}
