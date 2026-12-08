
package com.aiops.incidentplatform.incidents.entity;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "incidents")
public class IncidentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "service_name",
            nullable = false, length = 100)
    private String serviceName;

    @Column(name = "rule_code",
            nullable = false, length = 100)
    private String ruleCode;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private IncidentSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentStatus status;

    @Column(name = "event_count", nullable = false)
    private long eventCount;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "detected_at",
            nullable = false, updatable = false)
    private Instant detectedAt;

    protected IncidentEntity() {
    }

    public IncidentEntity(
            String serviceName,
            String ruleCode,
            String title,
            String description,
            IncidentSeverity severity,
            long eventCount,
            Instant windowStart,
            Instant windowEnd) {

        this.serviceName = serviceName;
        this.ruleCode = ruleCode;
        this.title = title;
        this.description = description;
        this.severity = severity;
        this.status = IncidentStatus.OPEN;
        this.eventCount = eventCount;
        this.windowStart = windowStart;
        this.windowEnd = windowEnd;

        this.detectedAt = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);
    }

    public void acknowledge() {

        if (status != IncidentStatus.OPEN) {
            throw new IllegalStateException(
                    "Only open incidents can be acknowledged"
            );
        }

        status = IncidentStatus.ACKNOWLEDGED;
    }

    public void resolve() {

        if (status != IncidentStatus.ACKNOWLEDGED) {
            throw new IllegalStateException(
                    "Only acknowledged incidents can be resolved"
            );
        }

        status = IncidentStatus.RESOLVED;
    }

    public UUID getId() {
        return id;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getRuleCode() {
        return ruleCode;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public IncidentSeverity getSeverity() {
        return severity;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public long getEventCount() {
        return eventCount;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public Instant getWindowEnd() {
        return windowEnd;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }
}
