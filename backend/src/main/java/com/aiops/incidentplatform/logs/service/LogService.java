package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.dto.LogPageResponse;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;

import com.aiops.incidentplatform.logs.exception.InvalidLogQueryException;

import com.aiops.incidentplatform.logs.model.LogEvent;
import com.aiops.incidentplatform.logs.model.LogLevel;

import com.aiops.incidentplatform.logs.repository.LogEventRepository;
import com.aiops.incidentplatform.logs.specification.LogEventSpecification;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class LogService {

    private final LogEventRepository logEventRepository;

    private final AiopsMetrics metrics;

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.desc("receivedAt"),
            Sort.Order.asc("id")
    );

    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "receivedAt",
            "timestamp",
            "serviceName",
            "level"
    );

    public LogService(
            LogEventRepository logEventRepository
    ) {

        this(
                logEventRepository,
                AiopsMetrics.disabled()
        );
    }

    @Autowired
    public LogService(
            LogEventRepository logEventRepository,
            AiopsMetrics metrics
    ) {

        this.logEventRepository =
                logEventRepository;

        this.metrics =
                metrics;
    }

    @Transactional
    public LogIngestionResponse ingestLog(
            LogIngestionRequest request
    ) {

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

        LogIngestionResponse response =
                toResponse(savedEntity);

        metrics.recordLogIngested(
                savedEntity.getLevel()
        );

        return response;
    }

    @Transactional(readOnly = true)
    public List<LogIngestionResponse> getLogs(
            LogLevel level,
            String serviceName
    ) {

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

            logs = logEventRepository.findAll(
                    DEFAULT_SORT
            );
        }

        return logs.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<LogIngestionResponse> getLogById(
            UUID id
    ) {

        return logEventRepository.findById(id)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public LogPageResponse getPaginatedLogs(
            LogLevel level,
            String serviceName,
            int page,
            int size,
            String sortBy,
            String direction,
            String from,
            String to
    ) {

        if (page < 0) {

            throw new InvalidLogQueryException(
                    "Page number must not be negative"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {

            throw new InvalidLogQueryException(
                    "Page size must be between 1 and 100"
            );
        }

        if ((long) page * size > Integer.MAX_VALUE) {

            throw new InvalidLogQueryException(
                    "Requested page offset is too large"
            );
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {

            throw new InvalidLogQueryException(
                    "Unsupported sorting field: " + sortBy
            );
        }

        Sort.Direction sortDirection;

        if ("ASC".equalsIgnoreCase(direction)) {

            sortDirection = Sort.Direction.ASC;

        } else if ("DESC".equalsIgnoreCase(direction)) {

            sortDirection = Sort.Direction.DESC;

        } else {

            throw new InvalidLogQueryException(
                    "Sort direction must be ASC or DESC"
            );
        }

        Instant fromTimestamp =
                parseTimestamp(from, "from");

        Instant toTimestamp =
                parseTimestamp(to, "to");

        if (
                fromTimestamp != null
                && toTimestamp != null
                && !fromTimestamp.isBefore(toTimestamp)
        ) {

            throw new InvalidLogQueryException(
                    "'from' timestamp must be before 'to' timestamp"
            );
        }

        Sort sort = Sort.by(
                new Sort.Order(sortDirection, sortBy),
                Sort.Order.asc("id")
        );

        Pageable pageable =
                PageRequest.of(page, size, sort);

        Page<LogEventEntity> logs =
                logEventRepository.findAll(

                        LogEventSpecification.withFilters(
                                level,
                                serviceName,
                                fromTimestamp,
                                toTimestamp
                        ),

                        pageable
                );

        return new LogPageResponse(
                logs.getContent()
                        .stream()
                        .map(this::toResponse)
                        .toList(),

                logs.getNumber(),
                logs.getSize(),
                logs.getTotalElements(),
                logs.getTotalPages(),
                logs.isFirst(),
                logs.isLast()
        );
    }

    private Instant parseTimestamp(
            String value,
            String parameterName
    ) {

        if (value == null) {
            return null;
        }

        Instant timestamp;

        try {

            timestamp = Instant.parse(value);

        } catch (DateTimeParseException exception) {

            throw new InvalidLogQueryException(
                    "Invalid '" + parameterName
                            + "' timestamp. Expected ISO-8601 format"
                            + ", for example 2026-12-06T00:00:00Z"
            );
        }

        if (timestamp.getNano() % 1000 != 0) {

            throw new InvalidLogQueryException(
                    "'" + parameterName
                            + "' timestamp must not exceed"
                            + " microsecond precision"
            );
        }

        return timestamp;
    }

    private LogIngestionResponse toResponse(
            LogEventEntity entity
    ) {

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
