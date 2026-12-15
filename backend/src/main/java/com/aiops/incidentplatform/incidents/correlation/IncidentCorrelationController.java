
package com.aiops.incidentplatform.incidents.correlation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentCorrelationController {

    private final IncidentCorrelationService correlationService;

    public IncidentCorrelationController(
            IncidentCorrelationService correlationService) {

        this.correlationService = correlationService;
    }

    @GetMapping("/{id}/related")
    public ResponseEntity<IncidentCorrelationResponse>
    getRelatedIncidents(

            @PathVariable("id")
            UUID id,

            @RequestParam(
                    name = "maxGapMinutes",
                    defaultValue = "10"
            )
            int maxGapMinutes,

            @RequestParam(
                    name = "page",
                    defaultValue = "0"
            )
            int page,

            @RequestParam(
                    name = "size",
                    defaultValue = "20"
            )
            int size) {

        return ResponseEntity.ok(
                correlationService.findRelatedIncidents(
                        id,
                        maxGapMinutes,
                        page,
                        size
                )
        );
    }
}
