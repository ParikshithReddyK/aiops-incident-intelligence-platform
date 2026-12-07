
package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogEvent;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class LogService {

    private final LogEventRepository logEventRepository;

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.desc("receivedAt"),
            Sort.Order.asc("id")
    );

    public LogService(LogEventRepository logEventRepository) {
        this.logEventRepository = logEventRepository;
    }

    @Transactional
    public LogIngestionResponse ingestLog(
            LogIngestionRequest request) {

        LogEvent logEvent = new LogEvent(
                UUID.randomUUID(),
                request.serviceName().trim(),
                request.level(),
                request.message(),
                request.timestamp().truncatedTo(ChronoUnit.MICROS),
                Instant.now().truncatedTo(ChronoUnit.MICROS)
        );

        LogEventEntity entity = new LogEventEntity(
                logEvent.id(),
                logEvent.serviceName(),
                logEvent.level(),
                logEvent.message(),
                logEvent.timestamp(),
                logEvent.receivedAt()
        );

        LogEventEntity savedEntity =
                logEventRepository.save(entity);

        return toResponse(savedEntity);
    }

    @Transactional(readOnly = true)
    public List<LogIngestionResponse> getLogs(
            LogLevel level,
            String serviceName) {

        List<LogEventEntity> logs;

        if (level != null && serviceName != null) {

            logs = logEventRepository.findByLevelAndServiceName(
                    level,
                    serviceName.trim(),
                    DEFAULT_SORT
            );

        } else if (level != null) {

            logs = logEventRepository.findByLevel(
                    level,
                    DEFAULT_SORT
            );

        } else if (serviceName != null) {

            logs = logEventRepository.findByServiceName(
                    serviceName.trim(),
                    DEFAULT_SORT
            );

        } else {

            logs = logEventRepository.findAll(DEFAULT_SORT);
        }

        return logs.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<LogIngestionResponse> getLogById(UUID id) {

        return logEventRepository.findById(id)
                .map(this::toResponse);
    }

    private LogIngestionResponse toResponse(
            LogEventEntity entity) {

        return new LogIngestionResponse(
                entity.getId(),
                entity.getServiceName(),
                entity.getLevel(),
                entity.getMessage(),
                entity.getTimestamp(),
                entity.getReceivedAt()
        );
    }
}
