package com.aiops.incidentplatform.logs.controller;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogPageResponse;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.service.LogService;
import com.aiops.incidentplatform.logs.exception.LogNotFoundException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/logs")
public class LogController {

    private final LogService logService;

    public LogController(LogService logService) {
        this.logService = logService;
    }


@GetMapping("/page")
public ResponseEntity<LogPageResponse> getPaginatedLogs(

        @RequestParam(name = "level", required = false)
        LogLevel level,

        @RequestParam(name = "serviceName", required = false)
        String serviceName,

        @RequestParam(name = "page", defaultValue = "0")
        int page,

        @RequestParam(name = "size", defaultValue = "20")
        int size,

        @RequestParam(name = "sortBy", defaultValue = "receivedAt")
        String sortBy,

        @RequestParam(name = "direction", defaultValue = "DESC")
        String direction,

        @RequestParam(name = "from", required = false)
        String from,

        @RequestParam(name = "to", required = false)
        String to) {

    return ResponseEntity.ok(
            logService.getPaginatedLogs(
                    level,
                    serviceName,
                    page,
                    size,
                    sortBy,
                    direction,
                    from,
                    to
            )
    );
}



    @PostMapping
    public ResponseEntity<LogIngestionResponse> ingestLog(
            @Valid @RequestBody LogIngestionRequest request) {

        LogIngestionResponse response =
                logService.ingestLog(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping
    public ResponseEntity<List<LogIngestionResponse>> getLogs(
            @RequestParam(name = "level", required = false)
            LogLevel level,

            @RequestParam(name = "serviceName", required = false)
            String serviceName) {

        return ResponseEntity.ok(
                logService.getLogs(level, serviceName)
        );
    }

    @GetMapping("/{id}")
public ResponseEntity<LogIngestionResponse> getLogById(
        @PathVariable("id") UUID id) {

    LogIngestionResponse response = logService.getLogById(id)
            .orElseThrow(() -> new LogNotFoundException(id));

    return ResponseEntity.ok(response);

    }
}
