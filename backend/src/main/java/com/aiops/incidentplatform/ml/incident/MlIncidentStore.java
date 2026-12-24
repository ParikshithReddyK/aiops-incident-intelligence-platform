package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.incidents.model.IncidentSeverity;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MlIncidentStore {

    /*
     * Retain the existing rule code as the canonical
     * ML incident deduplication key across detection modes.
     */
    public static final String RULE_CODE =
            "ML_STATISTICAL_ANOMALY";

    private static final String CREATE_INCIDENT = """
            WITH created_incident AS (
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
                VALUES (
                    :incidentId,
                    :serviceName,
                    :ruleCode,
                    :title,
                    :description,
                    :severity,
                    'OPEN',
                    :eventCount,
                    :windowStart,
                    :windowEnd,
                    :detectedAt
                )
                ON CONFLICT ON CONSTRAINT
                    uq_incident_detection_window
                DO NOTHING
                RETURNING id
            )
            """;

    private static final String INSERT_STATISTICAL = """
            INSERT INTO ml_anomaly_evidence (
                incident_id,
                algorithm,
                assessment,
                recorded_at
            )
            SELECT
                id,
                :algorithm,
                CAST(:evidenceJson AS jsonb),
                :detectedAt
            FROM created_incident
            """;

    private static final String INSERT_HYBRID = """
            INSERT INTO ml_hybrid_anomaly_evidence (
                incident_id,
                algorithm,
                evidence,
                recorded_at
            )
            SELECT
                id,
                :algorithm,
                CAST(:evidenceJson AS jsonb),
                :detectedAt
            FROM created_incident
            """;

    private final JdbcClient jdbc;

    public MlIncidentStore(
            DataSource dataSource
    ) {
        this.jdbc = JdbcClient.create(
                dataSource
        );
    }

    public record EvidenceRow(

            UUID incidentId,

            String algorithm,

            Instant recordedAt,

            String assessmentJson

    ) {
    }

    public int insertAnomaly(
            UUID incidentId,
            String serviceName,
            String title,
            String description,
            IncidentSeverity severity,
            long eventCount,
            Instant windowStart,
            Instant windowEnd,
            Instant detectedAt,
            String algorithm,
            String assessmentJson
    ) {

        return insertWithEvidence(
                INSERT_STATISTICAL,
                incidentId,
                serviceName,
                title,
                description,
                severity,
                eventCount,
                windowStart,
                windowEnd,
                detectedAt,
                algorithm,
                assessmentJson
        );
    }

    public int insertHybridAnomaly(
            UUID incidentId,
            String serviceName,
            String title,
            String description,
            IncidentSeverity severity,
            long eventCount,
            Instant windowStart,
            Instant windowEnd,
            Instant detectedAt,
            String algorithm,
            String evidenceJson
    ) {

        return insertWithEvidence(
                INSERT_HYBRID,
                incidentId,
                serviceName,
                title,
                description,
                severity,
                eventCount,
                windowStart,
                windowEnd,
                detectedAt,
                algorithm,
                evidenceJson
        );
    }

    private int insertWithEvidence(
            String evidenceStatement,
            UUID incidentId,
            String serviceName,
            String title,
            String description,
            IncidentSeverity severity,
            long eventCount,
            Instant windowStart,
            Instant windowEnd,
            Instant detectedAt,
            String algorithm,
            String evidenceJson
    ) {

        return jdbc.sql(
                        CREATE_INCIDENT + evidenceStatement
                )

                .param("incidentId", incidentId)

                .param("serviceName", serviceName)

                .param("ruleCode", RULE_CODE)

                .param("title", title)

                .param("description", description)

                .param("severity", severity.name())

                .param("eventCount", eventCount)

                .param(
                        "windowStart",
                        windowStart.atOffset(ZoneOffset.UTC)
                )

                .param(
                        "windowEnd",
                        windowEnd.atOffset(ZoneOffset.UTC)
                )

                .param(
                        "detectedAt",
                        detectedAt.atOffset(ZoneOffset.UTC)
                )

                .param("algorithm", algorithm)

                .param("evidenceJson", evidenceJson)

                .update();
    }

    public int insertStatisticalEvidence(
            UUID incidentId,
            String algorithm,
            String assessmentJson,
            Instant recordedAt
    ) {

        return jdbc.sql("""
                INSERT INTO ml_anomaly_evidence (
                    incident_id,
                    algorithm,
                    assessment,
                    recorded_at
                )
                VALUES (
                    :incidentId,
                    :algorithm,
                    CAST(:assessmentJson AS jsonb),
                    :recordedAt
                )
                """)

                .param("incidentId", incidentId)

                .param("algorithm", algorithm)

                .param("assessmentJson", assessmentJson)

                .param(
                        "recordedAt",
                        recordedAt.atOffset(ZoneOffset.UTC)
                )

                .update();
    }

    public Optional<EvidenceRow> findEvidence(
            UUID incidentId
    ) {

        return queryEvidence(
                """
                SELECT
                    incident_id,
                    algorithm,
                    recorded_at,
                    CAST(assessment AS text) AS assessment_json
                FROM ml_anomaly_evidence
                WHERE incident_id = :incidentId
                """,
                incidentId
        );
    }

    public Optional<EvidenceRow> findHybridEvidence(
            UUID incidentId
    ) {

        return queryEvidence(
                """
                SELECT
                    incident_id,
                    algorithm,
                    recorded_at,
                    CAST(evidence AS text) AS assessment_json
                FROM ml_hybrid_anomaly_evidence
                WHERE incident_id = :incidentId
                """,
                incidentId
        );
    }

    private Optional<EvidenceRow> queryEvidence(
            String sql,
            UUID incidentId
    ) {

        return jdbc.sql(sql)

                .param("incidentId", incidentId)

                .query(
                        (resultSet, rowNumber) ->
                                new EvidenceRow(

                                        resultSet.getObject(
                                                "incident_id",
                                                UUID.class
                                        ),

                                        resultSet.getString(
                                                "algorithm"
                                        ),

                                        resultSet.getObject(
                                                "recorded_at",
                                                OffsetDateTime.class
                                        ).toInstant(),

                                        resultSet.getString(
                                                "assessment_json"
                                        )
                                )
                )

                .optional();
    }
}
