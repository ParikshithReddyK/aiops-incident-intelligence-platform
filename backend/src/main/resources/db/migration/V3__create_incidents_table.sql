
CREATE TABLE incidents (
    id UUID PRIMARY KEY,
    service_name VARCHAR(100) NOT NULL,
    rule_code VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    severity VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL,
    event_count BIGINT NOT NULL,
    window_start TIMESTAMP WITH TIME ZONE NOT NULL,
    window_end TIMESTAMP WITH TIME ZONE NOT NULL,
    detected_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT chk_incident_severity
        CHECK (severity IN (
            'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'
        )),

    CONSTRAINT chk_incident_status
        CHECK (status IN (
            'OPEN', 'ACKNOWLEDGED', 'RESOLVED'
        )),

    CONSTRAINT chk_incident_event_count
        CHECK (event_count > 0),

    CONSTRAINT chk_incident_window
        CHECK (window_start < window_end),

    CONSTRAINT uq_incident_detection_window
        UNIQUE (
            service_name,
            rule_code,
            window_start,
            window_end
        )
);

CREATE INDEX idx_incidents_status_detected_at
    ON incidents (status, detected_at DESC);

CREATE INDEX idx_incidents_service_detected_at
    ON incidents (service_name, detected_at DESC);

CREATE INDEX idx_incidents_severity_detected_at
    ON incidents (severity, detected_at DESC);
