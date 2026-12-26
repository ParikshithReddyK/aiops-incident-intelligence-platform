package com.aiops.incidentplatform.common.metrics;

import com.aiops.incidentplatform.logs.model.LogLevel;

import com.aiops.incidentplatform.ml.analysis.MlHybridModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;

import io.micrometer.core.instrument.MeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Component
public final class AiopsMetrics {

    private static final Logger log =
            LoggerFactory.getLogger(AiopsMetrics.class);

    private static final AiopsMetrics DISABLED =
            new AiopsMetrics(null);

    private final MeterRegistry registry;

    public AiopsMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public static AiopsMetrics disabled() {
        return DISABLED;
    }

    public enum Outcome {
        SUCCESS,
        COMPLETED_WITH_FAILURES,
        FAILED,
        DISABLED,
        HTTP_ERROR,
        UNAVAILABLE,
        PROTOCOL_ERROR,
        CANDIDATES_FOUND,
        INSUFFICIENT_EVIDENCE,
        LIMIT_EXCEEDED,
        NOT_FOUND
    }

    public enum MlOperation {
        HEALTH,
        FEATURE_EXTRACTION,
        STATISTICAL_DETECTION,
        MODEL_INFORMATION,
        MODEL_PREDICTION
    }

    public void recordLogIngested(LogLevel level) {

        if (registry == null) {
            return;
        }

        Runnable increment = () -> counter(
                "aiops.logs.ingested",
                1,
                "level",
                tag(level)
        );

        if (TransactionSynchronizationManager
                .isActualTransactionActive()) {

            if (TransactionSynchronizationManager
                    .isSynchronizationActive()) {

                TransactionSynchronizationManager
                        .registerSynchronization(

                                new TransactionSynchronization() {

                                    @Override
                                    public void afterCommit() {
                                        increment.run();
                                    }
                                }
                        );
            } else {
                log.debug(
                        "Ingestion metric skipped because transaction synchronization is unavailable"
                );
            }

            return;
        }

        increment.run();
    }

    public void recordRuleIncidentsCreated(int count) {

        counter(
                "aiops.incidents.detected",
                count
        );
    }

    public void recordRuleEvaluation(Outcome outcome) {

        counter(
                "aiops.detection.rules",
                1,
                "outcome",
                tag(outcome)
        );
    }

    public void recordDetectionDuration(
            long startedAt,
            Outcome outcome
    ) {

        timer(
                "aiops.detection.duration",
                startedAt,
                "outcome",
                tag(outcome)
        );
    }

    public void recordMlRequest(
            MlOperation operation,
            Outcome outcome,
            long startedAt
    ) {

        counter(
                "aiops.ml.requests",
                1,
                "operation",
                tag(operation),
                "outcome",
                tag(outcome)
        );

        timer(
                "aiops.ml.request.duration",
                startedAt,
                "operation",
                tag(operation),
                "outcome",
                tag(outcome)
        );

        if (operation == MlOperation.MODEL_PREDICTION) {

            timer(
                    "aiops.ml.inference.duration",
                    startedAt,
                    "outcome",
                    tag(outcome)
            );
        }
    }

    public void recordMlRun(
            MlIncidentModels.RunSummary summary
    ) {

        counter("aiops.ml.incidents",
                summary.created(),
                "outcome", "created");

        counter("aiops.ml.incidents",
                summary.duplicates(),
                "outcome", "duplicate");

        counter("aiops.ml.incidents",
                summary.notFlagged(),
                "outcome", "not_flagged");

        counter("aiops.ml.incidents",
                summary.skipped(),
                "outcome", "skipped");

        counter("aiops.ml.incidents",
                summary.limited(),
                "outcome", "limited");

        counter("aiops.ml.incidents",
                summary.failed(),
                "outcome", "failed");

        if (summary.serviceLimitExceeded()) {

            counter(
                    "aiops.ml.collection.limits",
                    1,
                    "scope",
                    "services"
            );
        }
    }

    public void recordHybridAssessment(
            MlHybridModels.Assessment assessment
    ) {

        counter(
                "aiops.ml.assessments",
                1,
                "mode",
                tag(assessment.mode()),
                "decision",
                tag(assessment.decision()),
                "trigger",
                tag(assessment.trigger())
        );
    }

    public void recordMlDetectionDuration(
            long startedAt,
            Outcome outcome
    ) {

        timer(
                "aiops.ml.detection.duration",
                startedAt,
                "outcome",
                tag(outcome)
        );
    }

    public void recordRca(
            Outcome outcome,
            long startedAt
    ) {

        counter(
                "aiops.rca.requests",
                1,
                "outcome",
                tag(outcome)
        );

        timer(
                "aiops.rca.duration",
                startedAt,
                "outcome",
                tag(outcome)
        );
    }

    private void counter(
            String name,
            double amount,
            String... tags
    ) {

        if (registry == null || amount <= 0) {
            return;
        }

        safely(() -> registry.counter(
                name,
                tags
        ).increment(amount));
    }

    private void timer(
            String name,
            long startedAt,
            String... tags
    ) {

        if (registry == null) {
            return;
        }

        long elapsed =
                Math.max(
                        0,
                        System.nanoTime() - startedAt
                );

        safely(() -> registry.timer(
                name,
                tags
        ).record(
                elapsed,
                TimeUnit.NANOSECONDS
        ));
    }

    private void safely(Runnable operation) {

        try {
            operation.run();

        } catch (RuntimeException exception) {

            log.debug(
                    "Metric recording failed",
                    exception
            );
        }
    }

    private static String tag(Enum<?> value) {

        return value.name()
                .toLowerCase(Locale.ROOT);
    }
}
