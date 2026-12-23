CREATE TABLE ml_anomaly_evidence (

    incident_id UUID PRIMARY KEY,

    algorithm VARCHAR(100) NOT NULL,

    assessment JSONB NOT NULL,

    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_ml_anomaly_evidence_incident
        FOREIGN KEY (incident_id)
        REFERENCES incidents(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_ml_anomaly_evidence_assessment
        CHECK ((
            jsonb_typeof(assessment) = 'object'
            AND assessment ->> 'status' = 'ANOMALY_DETECTED'
            AND assessment -> 'isAnomaly' = 'true'::jsonb
        ) IS TRUE)

);
