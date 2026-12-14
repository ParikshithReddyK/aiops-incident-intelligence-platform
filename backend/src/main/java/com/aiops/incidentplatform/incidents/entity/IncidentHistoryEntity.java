
package com.aiops.incidentplatform.incidents.entity;

import com.aiops.incidentplatform.incidents.model.IncidentAction;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "incident_history")
public class IncidentHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            name = "incident_id",
            nullable = false,
            updatable = false
    )
    private UUID incidentId;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "action",
            nullable = false,
            length = 20,
            updatable = false
    )
    private IncidentAction action;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "previous_status",
            nullable = false,
            length = 20,
            updatable = false
    )
    private IncidentStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "new_status",
            nullable = false,
            length = 20,
            updatable = false
    )
    private IncidentStatus newStatus;

    @Column(
            name = "transitioned_at",
            nullable = false,
            updatable = false
    )
    private Instant transitionedAt;

    protected IncidentHistoryEntity() {
    }

    public IncidentHistoryEntity(
            UUID incidentId,
            IncidentAction action,
            IncidentStatus previousStatus,
            IncidentStatus newStatus) {

        this.incidentId = incidentId;
        this.action = action;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;

        this.transitionedAt =
                Instant.now()
                        .truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public UUID getIncidentId() {
        return incidentId;
    }

    public IncidentAction getAction() {
        return action;
    }

    public IncidentStatus getPreviousStatus() {
        return previousStatus;
    }

    public IncidentStatus getNewStatus() {
        return newStatus;
    }

    public Instant getTransitionedAt() {
        return transitionedAt;
    }
}
