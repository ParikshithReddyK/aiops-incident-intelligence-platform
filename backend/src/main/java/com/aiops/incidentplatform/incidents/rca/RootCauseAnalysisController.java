package com.aiops.incidentplatform.incidents.rca;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
public class RootCauseAnalysisController {

    private final RootCauseAnalysisService analysisService;

    public RootCauseAnalysisController(
            RootCauseAnalysisService analysisService
    ) {

        this.analysisService =
                analysisService;
    }

    @GetMapping("/{incidentId}/root-cause-analysis")
    public ResponseEntity<RootCauseAnalysisResponse>
    analyzeIncident(

            @PathVariable("incidentId")
            UUID incidentId

    ) {

        return ResponseEntity.ok(

                analysisService.analyze(
                        incidentId
                )
        );
    }
}
