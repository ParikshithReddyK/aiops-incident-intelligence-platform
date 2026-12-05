package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.model.LogEvent;
import com.aiops.incidentplatform.logs.model.LogLevel;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

        return toResponse(logEvent);
    }

    public List<LogIngestionResponse> getLogs(
            LogLevel level,
            String serviceName) {

        return logStore.values()
                .stream()
                .filter(log -> level == null
                        || log.level() == level)
                .filter(log -> serviceName == null
                        || log.serviceName()
                              .equals(serviceName.trim()))
                .sorted(Comparator
                        .comparing(LogEvent::receivedAt)
                        .reversed()
                        .thenComparing(LogEvent::id))
                .map(this::toResponse)
                .toList();
    }

    public Optional<LogIngestionResponse> getLogById(
            UUID id) {

        return Optional.ofNullable(logStore.get(id))
                .map(this::toResponse);
    }

    private LogIngestionResponse toResponse(
            LogEvent logEvent) {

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
