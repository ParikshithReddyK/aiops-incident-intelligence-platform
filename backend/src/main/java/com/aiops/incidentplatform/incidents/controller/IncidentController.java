
package com.aiops.incidentplatform.incidents.controller;

import com.aiops.incidentplatform.incidents.dto.IncidentPageResponse;
import com.aiops.incidentplatform.incidents.dto.IncidentResponse;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.service.IncidentService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.aiops.incidentplatform.incidents.dto.IncidentHistoryResponse;

import java.util.List;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(
            IncidentService incidentService) {

        this.incidentService = incidentService;
    }


@GetMapping("/{id}/history")
public ResponseEntity<List<IncidentHistoryResponse>>
getIncidentHistory(@PathVariable("id") UUID id) {

    return ResponseEntity.ok(
            incidentService.getIncidentHistory(id)
    );
}


    @GetMapping
    public ResponseEntity<IncidentPageResponse> getIncidents(

            @RequestParam(name = "status", required = false)
            IncidentStatus status,

            @RequestParam(name = "severity", required = false)
            IncidentSeverity severity,

            @RequestParam(name = "serviceName", required = false)
            String serviceName,

            @RequestParam(name = "page", defaultValue = "0")
            int page,

            @RequestParam(name = "size", defaultValue = "20")
            int size) {

        return ResponseEntity.ok(
                incidentService.getIncidents(
                        status,
                        severity,
                        serviceName,
                        page,
                        size
                )
        );
    }


@PatchMapping("/{id}/acknowledge")
public ResponseEntity<IncidentResponse> acknowledgeIncident(
        @PathVariable("id") UUID id) {

    return ResponseEntity.ok(
            incidentService.acknowledgeIncident(id)
    );
}

@PatchMapping("/{id}/resolve")
public ResponseEntity<IncidentResponse> resolveIncident(
        @PathVariable("id") UUID id) {

    return ResponseEntity.ok(
            incidentService.resolveIncident(id)
    );
}


    @GetMapping("/{id}")
    public ResponseEntity<IncidentResponse> getIncidentById(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(
                incidentService.getIncidentById(id)
        );
    }
}
