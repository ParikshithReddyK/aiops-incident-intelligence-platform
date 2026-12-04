package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.model.LogEvent;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LogService {

    private final Map<UUID, LogEvent> logStore =
            new ConcurrentHashMap<>();

    public LogIngestionResponse ingestLog(
            LogIngestionRequest request) {

        LogEvent logEvent = new LogEvent(
                UUID.randomUUID(),
                request.serviceName().trim(),
                request.level(),
                request.message(),
                request.timestamp(),
                Instant.now()
        );

        logStore.put(logEvent.id(), logEvent);

        return new LogIngestionResponse(
                logEvent.id(),
                logEvent.serviceName(),
                logEvent.level(),
                logEvent.message(),
                logEvent.timestamp(),
                logEvent.receivedAt()
        );
    }
}
