package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class MlIncidentDetectionService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    MlIncidentDetectionService.class
            );

    private final MlAnomalyAnalysisService analysisService;

    private final MlIncidentService incidentService;

    public MlIncidentDetectionService(
            MlAnomalyAnalysisService analysisService,
            MlIncidentService incidentService
    ) {

        this.analysisService = analysisService;

        this.incidentService = incidentService;
    }

    public MlIncidentModels.RunSummary detectLastCompletedWindow(
            Instant now
    ) {

        MlAnalysisModels.RunResult run =
                analysisService.analyzeLastCompletedWindow(
                        now
                );

        int created = 0;

        int duplicates = 0;

        int notFlagged = 0;

        int skipped = 0;

        int limited = 0;

        int failed = 0;

        for (
                MlAnalysisModels.ServiceResult result
                : run.results()
        ) {

            switch (result.outcome()) {

                case ASSESSED -> {

                    try {

                        MlIncidentModels.WriteResult writeResult =
                                incidentService.persistIfAnomalous(
                                        result.assessment(),
                                        now
                                );

                        switch (writeResult.outcome()) {

                            case CREATED -> created++;

                            case DUPLICATE -> duplicates++;

                            case NOT_FLAGGED -> notFlagged++;
                        }

                    } catch (RuntimeException exception) {

                        failed++;

                        log.warn(
                                "ML incident persistence failed: {}",
                                exception.getClass()
                                        .getSimpleName()
                        );
                    }
                }

                case NO_CURRENT_LOGS,
                     INSUFFICIENT_HISTORY -> skipped++;

                case WINDOW_LIMIT_EXCEEDED,
                     ANALYSIS_LIMIT_EXCEEDED -> limited++;

                case ML_HTTP_ERROR,
                     ML_UNAVAILABLE,
                     ML_PROTOCOL_ERROR,
                     ANALYSIS_FAILED -> failed++;
            }
        }

        return new MlIncidentModels.RunSummary(

                run.windowStart(),

                run.windowEnd(),

                created,

                duplicates,

                notFlagged,

                skipped,

                limited,

                failed,

                run.serviceLimitExceeded()
        );
    }
}
