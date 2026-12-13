
package com.aiops.incidentplatform.incidents.repository;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

import java.time.Instant;
import java.util.UUID;

public interface IncidentRepository
        extends JpaRepository<IncidentEntity, UUID>,
                JpaSpecificationExecutor<IncidentEntity> {

    boolean existsByServiceNameAndRuleCodeAndWindowStartAndWindowEnd(
            String serviceName,
            String ruleCode,
            Instant windowStart,
            Instant windowEnd
    );


@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("""
        SELECT i
        FROM IncidentEntity i
        WHERE i.id = :id
        """)
Optional<IncidentEntity> findByIdForUpdate(
        @Param("id") UUID id
);


    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO incidents (
                id,
                service_name,
                rule_code,
                title,
                description,
                severity,
                status,
                event_count,
                window_start,
                window_end,
                detected_at
            )
            SELECT
                gen_random_uuid(),
                service_name,
                'ERROR_FREQUENCY',
                'High error frequency',
                CONCAT(
                    COUNT(*),
                    ' ERROR events detected. Threshold: ',
                    :threshold
                ),
                :severity,
                'OPEN',
                COUNT(*),
                :windowStart,
                :windowEnd,
                :detectedAt
            FROM log_events
            WHERE level = 'ERROR'
              AND event_timestamp >= :windowStart
              AND event_timestamp < :windowEnd
            GROUP BY service_name
            HAVING COUNT(*) >= :threshold
            ORDER BY service_name
            ON CONFLICT ON CONSTRAINT
                uq_incident_detection_window
            DO NOTHING
            """, nativeQuery = true)
    int detectAndInsertIncidents(
            @Param("windowStart") Instant windowStart,
            @Param("windowEnd") Instant windowEnd,
            @Param("threshold") int threshold,
            @Param("severity") String severity,
            @Param("detectedAt") Instant detectedAt
    );
}
