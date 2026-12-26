package com.aiops.incidentplatform.ml.incident;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;
import com.aiops.incidentplatform.common.metrics.AiopsMetrics.Outcome;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;
import com.aiops.incidentplatform.ml.analysis.MlHybridModels;

import com.aiops.incidentplatform.ml.config.MlHybridProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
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

    private final AiopsMetrics metrics;

    public MlIncidentDetectionService(
            MlAnomalyAnalysisService analysisService,
            MlIncidentService incidentService
    ) {

        this(
                analysisService,
                incidentService,
                AiopsMetrics.disabled()
        );
    }

    @Autowired
    public MlIncidentDetectionService(
            MlAnomalyAnalysisService analysisService,
            MlIncidentService incidentService,
            AiopsMetrics metrics
    ) {

        this.analysisService = analysisService;

        this.incidentService = incidentService;

        this.metrics = metrics;
    }

    public MlIncidentModels.RunSummary detectLastCompletedWindow(
            Instant now
    ) {

        long startedAt =
                System.nanoTime();

        Outcome outcome =
                Outcome.FAILED;

        try {

            MlIncidentModels.RunSummary summary =
                    executeDetection(now);

            metrics.recordMlRun(
                    summary
            );

            if (summary.failed() > 0) {

                outcome =
                        Outcome.COMPLETED_WITH_FAILURES;

            } else if (
                    summary.limited() > 0
                    || summary.serviceLimitExceeded()
            ) {

                outcome =
                        Outcome.LIMIT_EXCEEDED;

            } else {

                outcome =
                        Outcome.SUCCESS;
            }

            return summary;

        } finally {

            metrics.recordMlDetectionDuration(
                    startedAt,
                    outcome
            );
        }
    }

    private MlIncidentModels.RunSummary executeDetection(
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

            MlHybridModels.Assessment hybrid =
                    result.hybridAssessment();

            if (hybrid != null) {

                metrics.recordHybridAssessment(
                        hybrid
                );
            }

            if (
                    hybrid != null
                    && !hybrid.isAnomaly()
            ) {

                if (
                        hybrid.decision()
                        == MlHybridModels.Decision.NO_ANOMALY_DETECTED
                ) {

                    notFlagged++;

                } else if (hasRelevantFailure(hybrid)) {

                    failed++;

                } else {

                    skipped++;
                }

                continue;
            }

            if (
                    hybrid != null

                    || result.outcome()
                            == MlAnalysisModels.Outcome.ASSESSED
            ) {

                try {

                    MlIncidentModels.WriteResult writeResult;

                    if (hybrid != null) {

                        writeResult =
                                incidentService.persistHybridIfAnomalous(
                                        result,
                                        now
                                );

                    } else {

                        writeResult =
                                incidentService.persistIfAnomalous(
                                        result.assessment(),
                                        now
                                );
                    }

                    switch (writeResult.outcome()) {

                        case CREATED ->
                                created++;

                        case DUPLICATE ->
                                duplicates++;

                        case NOT_FLAGGED ->
                                notFlagged++;
                    }

                } catch (RuntimeException exception) {

                    failed++;

                    log.warn(
                            "ML incident persistence failed: {}",
                            exception.getClass()
                                    .getSimpleName()
                    );
                }

                continue;
            }

            switch (result.outcome()) {

                case NO_CURRENT_LOGS,
                     INSUFFICIENT_HISTORY -> skipped++;

                case WINDOW_LIMIT_EXCEEDED,
                     ANALYSIS_LIMIT_EXCEEDED -> limited++;

                case ML_HTTP_ERROR,
                     ML_UNAVAILABLE,
                     ML_PROTOCOL_ERROR,
                     ANALYSIS_FAILED -> failed++;

                case ASSESSED ->

                        throw new IllegalStateException(
                                "Unexpected assessed result"
                        );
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

    private boolean hasRelevantFailure(
            MlHybridModels.Assessment hybrid
    ) {

        if (
                isFailure(
                        hybrid.statisticalStatus()
                )
        ) {

            return true;
        }

        return hybrid.mode()
                == MlHybridProperties.Mode.HYBRID

                && isFailure(
                        hybrid.model().status()
                );
    }

    private boolean isFailure(
            MlHybridModels.DetectorStatus status
    ) {

        return switch (status) {

            case HTTP_ERROR,
                 UNAVAILABLE,
                 PROTOCOL_ERROR,
                 FAILED -> true;

            default -> false;
        };
    }
}
