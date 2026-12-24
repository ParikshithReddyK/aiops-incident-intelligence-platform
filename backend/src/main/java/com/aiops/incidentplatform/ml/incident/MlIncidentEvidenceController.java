package com.aiops.incidentplatform.ml.incident;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
public class MlIncidentEvidenceController {

    private final MlIncidentService incidentService;

    public MlIncidentEvidenceController(
            MlIncidentService incidentService
    ) {

        this.incidentService = incidentService;
    }

    @GetMapping("/{incidentId}/anomaly-evidence")
    public ResponseEntity<MlIncidentModels.EvidenceResponse> getEvidence(

            @PathVariable("incidentId")
            UUID incidentId
    ) {

        return ResponseEntity.of(
                incidentService.findEvidence(
                        incidentId
                )
        );
    }

    @GetMapping("/{incidentId}/hybrid-evidence")
    public ResponseEntity<MlIncidentModels.HybridEvidenceResponse> getHybridEvidence(

            @PathVariable("incidentId")
            UUID incidentId
    ) {

        return ResponseEntity.of(
                incidentService.findHybridEvidence(
                        incidentId
                )
        );
    }
}
