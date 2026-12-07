
package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LogServiceTest {

    private LogService logService;
    private LogEventRepository logEventRepository;

    @BeforeEach
    void setUp() {

        logEventRepository = mock(LogEventRepository.class);

        logService = new LogService(logEventRepository);

        when(logEventRepository.save(any(LogEventEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldIngestLogSuccessfully() {

        Instant timestamp =
                Instant.parse("2026-12-06T06:30:00Z");

        LogIngestionRequest request = new LogIngestionRequest(
                "payment-service",
                LogLevel.ERROR,
                "Database connection timed out",
                timestamp
        );

        Instant beforeIngestion =
                Instant.now().truncatedTo(ChronoUnit.MICROS);

        LogIngestionResponse response =
                logService.ingestLog(request);

        Instant afterIngestion =
                Instant.now().truncatedTo(ChronoUnit.MICROS);

        assertNotNull(response.id());
        assertEquals("payment-service", response.serviceName());
        assertEquals(LogLevel.ERROR, response.level());
        assertEquals(request.message(), response.message());
        assertEquals(timestamp, response.timestamp());
        assertNotNull(response.receivedAt());

        assertFalse(response.receivedAt().isBefore(beforeIngestion));
        assertFalse(response.receivedAt().isAfter(afterIngestion));

        verify(logEventRepository).save(any(LogEventEntity.class));
    }

    @Test
    void shouldGenerateUniqueIdsForEachLog() {

        LogIngestionRequest request = new LogIngestionRequest(
                "order-service",
                LogLevel.INFO,
                "Order created successfully",
                Instant.now()
        );

        LogIngestionResponse first =
                logService.ingestLog(request);

        LogIngestionResponse second =
                logService.ingestLog(request);

        assertNotEquals(first.id(), second.id());

        verify(logEventRepository, times(2))
                .save(any(LogEventEntity.class));
    }

    @Test
    void shouldTrimServiceName() {

        LogIngestionRequest request = new LogIngestionRequest(
                "  payment-service  ",
                LogLevel.WARN,
                "Slow database response",
                Instant.now()
        );

        LogIngestionResponse response =
                logService.ingestLog(request);

        assertEquals("payment-service", response.serviceName());
    }

    @Test
    void shouldNormalizeTimestampToMicroseconds() {

        LogIngestionRequest request = new LogIngestionRequest(
                "payment-service",
                LogLevel.INFO,
                "Timestamp precision test",
                Instant.parse("2026-12-06T06:30:00.123456789Z")
        );

        LogIngestionResponse response =
                logService.ingestLog(request);

        assertEquals(
                Instant.parse("2026-12-06T06:30:00.123456Z"),
                response.timestamp()
        );
    }
}
