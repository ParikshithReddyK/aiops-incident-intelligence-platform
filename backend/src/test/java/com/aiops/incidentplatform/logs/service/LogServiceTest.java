package com.aiops.incidentplatform.logs.service;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LogServiceTest {

    private LogService logService;

    @BeforeEach
    void setUp() {
        logService = new LogService();
    }

    @Test
    void shouldIngestLogSuccessfully() {

        Instant timestamp =
                Instant.parse("2026-12-04T10:30:00Z");

        LogIngestionRequest request =
                new LogIngestionRequest(
                        "payment-service",
                        LogLevel.ERROR,
                        "Database connection timed out",
                        timestamp
                );

        Instant beforeIngestion = Instant.now();

        LogIngestionResponse response =
                logService.ingestLog(request);

        Instant afterIngestion = Instant.now();

        assertNotNull(response.id());
        assertEquals("payment-service", response.serviceName());
        assertEquals(LogLevel.ERROR, response.level());
        assertEquals(request.message(), response.message());
        assertEquals(timestamp, response.timestamp());
        assertNotNull(response.receivedAt());

        assertFalse(response.receivedAt().isBefore(beforeIngestion));
        assertFalse(response.receivedAt().isAfter(afterIngestion));
    }

    @Test
    void shouldGenerateUniqueIdsForEachLog() {

        LogIngestionRequest request =
                new LogIngestionRequest(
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
    }

    @Test
    void shouldTrimServiceName() {

        LogIngestionRequest request =
                new LogIngestionRequest(
                        "  payment-service  ",
                        LogLevel.WARN,
                        "Slow database response",
                        Instant.now()
                );

        LogIngestionResponse response =
                logService.ingestLog(request);

        assertEquals("payment-service", response.serviceName());
    }
}
