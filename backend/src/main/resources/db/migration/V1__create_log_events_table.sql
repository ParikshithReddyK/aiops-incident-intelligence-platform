CREATE TABLE log_events (
    id UUID PRIMARY KEY,
    service_name VARCHAR(100) NOT NULL,
    level VARCHAR(10) NOT NULL,
    message TEXT NOT NULL,
    event_timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT chk_log_level
        CHECK (level IN ('TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR')),

    CONSTRAINT chk_log_message_length
        CHECK (char_length(message) BETWEEN 1 AND 10000)
);

CREATE INDEX idx_log_events_received_at
    ON log_events (received_at DESC);

CREATE INDEX idx_log_events_level_received_at
    ON log_events (level, received_at DESC);

CREATE INDEX idx_log_events_service_received_at
    ON log_events (service_name, received_at DESC);
