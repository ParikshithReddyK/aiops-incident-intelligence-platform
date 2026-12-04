package com.aiops.incidentplatform.logs.controller;

import com.aiops.incidentplatform.logs.dto.LogIngestionRequest;
import com.aiops.incidentplatform.logs.dto.LogIngestionResponse;
import com.aiops.incidentplatform.logs.service.LogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/logs")
public class LogController {

    private final LogService logService;

    public LogController(LogService logService) {
        this.logService = logService;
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
}
