package com.aiops.incidentplatform.incidents.rca;

import com.aiops.incidentplatform.logs.model.LogLevel;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class RootCauseModels {

    public static final int MAX_LOG_SIGNALS = 5000;

    public static final int MAX_RELATED_SERVICES = 20;

    public static final int MAX_CANDIDATES = 10;

    public static final int MAX_EVIDENCE_PER_CANDIDATE = 5;

    private RootCauseModels() {
    }

    public enum CauseCategory {

        DATABASE_CONNECTIVITY,

        RESOURCE_EXHAUSTION,

        AUTHENTICATION_AUTHORIZATION,

        NETWORK_CONNECTIVITY,

        DEPENDENCY_TIMEOUT,

        APPLICATION_FAILURE
    }

    public enum AnalysisStatus {

        CANDIDATES_FOUND,

        INSUFFICIENT_EVIDENCE
    }

    public record LogSignal(

            UUID logId,

            String serviceName,

            LogLevel level,

            String message,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant timestamp

    ) {

        public LogSignal {

            Objects.requireNonNull(
                    logId,
                    "Log ID is required"
            );

            requireServiceName(
                    serviceName
            );

            Objects.requireNonNull(
                    level,
                    "Log level is required"
            );

            Objects.requireNonNull(
                    message,
                    "Log message is required"
            );

            Objects.requireNonNull(
                    timestamp,
                    "Log timestamp is required"
            );
        }
    }

    public record AnalysisRequest(

            UUID incidentId,

            String serviceName,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowStart,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowEnd,

            Set<String> relatedServices,

            List<LogSignal> logs

    ) {

        public AnalysisRequest {

            Objects.requireNonNull(
                    incidentId,
                    "Incident ID is required"
            );

            requireServiceName(
                    serviceName
            );

            Objects.requireNonNull(
                    windowStart,
                    "Window start is required"
            );

            Objects.requireNonNull(
                    windowEnd,
                    "Window end is required"
            );

            if (!windowStart.isBefore(windowEnd)) {

                throw new IllegalArgumentException(
                        "Window start must be before window end"
                );
            }

            relatedServices =
                    Set.copyOf(relatedServices);

            logs =
                    List.copyOf(logs);

            if (
                    relatedServices.size()
                    > MAX_RELATED_SERVICES
            ) {

                throw new IllegalArgumentException(
                        "Too many related services"
                );
            }

            relatedServices.forEach(
                    RootCauseModels::requireServiceName
            );

            if (
                    logs.size()
                    > MAX_LOG_SIGNALS
            ) {

                throw new IllegalArgumentException(
                        "Maximum log signal count exceeded"
                );
            }

            Set<UUID> logIds =
                    new HashSet<>();

            for (LogSignal signal : logs) {

                if (!logIds.add(signal.logId())) {

                    throw new IllegalArgumentException(
                            "Duplicate log signal ID"
                    );
                }
            }
        }
    }

    public record Evidence(

            UUID logId,

            LogLevel level,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant timestamp,

            String indicator

    ) {
    }

    public record Candidate(

            CauseCategory category,

            String serviceName,

            String title,

            int score,

            int supportingLogCount,

            int errorLogCount,

            int warningLogCount,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant firstObservedAt,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant lastObservedAt,

            List<Evidence> evidence,

            List<String> investigationSteps

    ) {

        public Candidate {

            evidence =
                    List.copyOf(evidence);

            investigationSteps =
                    List.copyOf(investigationSteps);
        }
    }

    public record AnalysisResult(

            UUID incidentId,

            String serviceName,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowStart,

            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant windowEnd,

            List<String> relatedServices,

            AnalysisStatus status,

            int suppliedLogCount,

            int eligibleLogCount,

            int matchedLogCount,

            int unmatchedLogCount,

            int totalCandidateCount,

            List<Candidate> candidates

    ) {

        public AnalysisResult {

            relatedServices =
                    List.copyOf(relatedServices);

            candidates =
                    List.copyOf(candidates);
        }
    }

    private static void requireServiceName(
            String serviceName
    ) {

        if (
                serviceName == null
                || serviceName.isBlank()
        ) {

            throw new IllegalArgumentException(
                    "Service name is required"
            );
        }
    }
}
