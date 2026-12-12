package com.facilityops.governance;

import com.facilityops.auth.User;
import com.facilityops.common.model.AuditableEntity;
import com.facilityops.facility.Facility;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_execution_logs")
public class AgentExecutionLog extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by")
    private User triggeredBy;

    @Column(name = "agent_name", nullable = false, length = 40)
    private String agentName;

    @Column(name = "execution_status", nullable = false, length = 24)
    private String executionStatus;

    @Column(name = "correlation_id", nullable = false, length = 64)
    private String correlationId;

    @Column(name = "input_records_processed", nullable = false)
    private int inputRecordsProcessed;

    @Column(name = "recommendations_generated", nullable = false)
    private int recommendationsGenerated;

    @Column(name = "alerts_triggered", nullable = false)
    private int alertsTriggered;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt = Instant.now();

    public AgentExecutionLog() {}

    public AgentExecutionLog(UUID id, Facility facility, User triggeredBy, String agentName, String executionStatus,
                             String correlationId, int inputRecordsProcessed, int recommendationsGenerated,
                             int alertsTriggered, long durationMs, String summary, String errorMessage) {
        this.id = id;
        this.facility = facility;
        this.triggeredBy = triggeredBy;
        this.agentName = agentName;
        this.executionStatus = executionStatus;
        this.correlationId = correlationId;
        this.inputRecordsProcessed = inputRecordsProcessed;
        this.recommendationsGenerated = recommendationsGenerated;
        this.alertsTriggered = alertsTriggered;
        this.durationMs = durationMs;
        this.summary = summary;
        this.errorMessage = errorMessage;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public User getTriggeredBy() { return triggeredBy; }
    public String getAgentName() { return agentName; }
    public String getExecutionStatus() { return executionStatus; }
    public String getCorrelationId() { return correlationId; }
    public int getInputRecordsProcessed() { return inputRecordsProcessed; }
    public int getRecommendationsGenerated() { return recommendationsGenerated; }
    public int getAlertsTriggered() { return alertsTriggered; }
    public long getDurationMs() { return durationMs; }
    public String getSummary() { return summary; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getExecutedAt() { return executedAt; }
}
