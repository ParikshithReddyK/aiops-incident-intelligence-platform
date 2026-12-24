CREATE TABLE ml_hybrid_anomaly_evidence (
    incident_id UUID PRIMARY KEY,

    algorithm VARCHAR(100) NOT NULL,

    evidence JSONB NOT NULL,

    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_ml_hybrid_evidence_incident
        FOREIGN KEY (incident_id)
        REFERENCES incidents(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_ml_hybrid_evidence_payload
        CHECK ((
            jsonb_typeof(evidence) = 'object'

            AND evidence ->> 'schemaVersion' = '1.0'

            AND evidence ->> 'decision' = 'ANOMALY_DETECTED'

            AND evidence ->> 'mode' IN (
                'SHADOW', 'HYBRID'
            )

            AND evidence ->> 'trigger' IN (
                'STATISTICAL', 'MODEL', 'BOTH'
            )

            AND (
                evidence ->> 'mode' = 'HYBRID'
                OR evidence ->> 'trigger' = 'STATISTICAL'
            )
        ) IS TRUE)
);
