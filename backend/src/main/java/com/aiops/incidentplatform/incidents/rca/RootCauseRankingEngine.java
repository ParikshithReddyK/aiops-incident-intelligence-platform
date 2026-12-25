package com.aiops.incidentplatform.incidents.rca;

import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static com.aiops.incidentplatform.incidents.rca.RootCauseModels.*;

@Component
public class RootCauseRankingEngine {

    private static final List<Rule> RULES =
            List.of(

                    new Rule(
                            CauseCategory.DATABASE_CONNECTIVITY,
                            "Suspected database connectivity failure",
                            30,

                            List.of(
                                    "database connection refused",
                                    "database connection pool exhausted",
                                    "database connection failed",
                                    "database connection timed out",
                                    "database request timed out",
                                    "database unavailable",
                                    "jdbc connection failed",
                                    "sqltransientconnectionexception"
                            ),

                            List.of(
                                    "Check database availability and connectivity.",
                                    "Inspect connection pool utilization and limits.",
                                    "Review database server logs and connection failures.",
                                    "Check recent database or configuration changes."
                            )
                    ),

                    new Rule(
                            CauseCategory.RESOURCE_EXHAUSTION,
                            "Suspected resource exhaustion",
                            30,

                            List.of(
                                    "out of memory",
                                    "outofmemoryerror",
                                    "disk full",
                                    "no space left on device",
                                    "too many open files",
                                    "thread pool exhausted",
                                    "cannot allocate memory"
                            ),

                            List.of(
                                    "Review memory, CPU and disk utilization.",
                                    "Inspect JVM heap usage and garbage collection.",
                                    "Check thread pools and operating system limits.",
                                    "Review workload changes before the incident."
                            )
                    ),

                    new Rule(
                            CauseCategory.AUTHENTICATION_AUTHORIZATION,
                            "Suspected authentication or authorization failure",
                            30,

                            List.of(
                                    "authentication failed",
                                    "invalid credentials",
                                    "access denied",
                                    "permission denied",
                                    "unauthorized",
                                    "forbidden"
                            ),

                            List.of(
                                    "Review authentication and authorization logs.",
                                    "Verify credential validity and recent rotations.",
                                    "Check service roles and permissions.",
                                    "Inspect identity provider availability."
                            )
                    ),

                    new Rule(
                            CauseCategory.NETWORK_CONNECTIVITY,
                            "Suspected network connectivity failure",
                            25,

                            List.of(
                                    "connection refused",
                                    "connection reset",
                                    "network unreachable",
                                    "unknownhostexception",
                                    "dns resolution failed",
                                    "failed to resolve host",
                                    "no route to host"
                            ),

                            List.of(
                                    "Verify connectivity between affected services.",
                                    "Inspect DNS resolution and routing.",
                                    "Review firewall and network configuration changes.",
                                    "Check upstream service health."
                            )
                    ),

                    new Rule(
                            CauseCategory.DEPENDENCY_TIMEOUT,
                            "Suspected dependency timeout",
                            15,

                            List.of(
                                    "timed out",
                                    "timeout",
                                    "deadline exceeded",
                                    "read timeout",
                                    "sockettimeoutexception"
                            ),

                            List.of(
                                    "Review upstream dependency response times.",
                                    "Inspect request duration and timeout settings.",
                                    "Check dependency saturation and retry behavior.",
                                    "Correlate failures with upstream service logs."
                            )
                    ),

                    new Rule(
                            CauseCategory.APPLICATION_FAILURE,
                            "Suspected application execution failure",
                            10,

                            List.of(
                                    "unhandled exception",
                                    "uncaught exception",
                                    "nullpointerexception",
                                    "illegalstateexception",
                                    "application exception",
                                    "transaction execution failed"
                            ),

                            List.of(
                                    "Inspect application exception stack traces.",
                                    "Review recently deployed application changes.",
                                    "Identify failing code paths and input conditions.",
                                    "Reproduce the issue in a controlled environment."
                            )
                    )
            );

    public AnalysisResult analyze(
            AnalysisRequest request
    ) {

        Objects.requireNonNull(
                request,
                "Analysis request is required"
        );

        Map<CandidateKey, List<MatchedSignal>> groups =
                new HashMap<>();

        int eligibleCount = 0;

        int matchedCount = 0;

        for (LogSignal signal : request.logs()) {

            if (!isEligible(request, signal)) {

                continue;
            }

            eligibleCount++;

            Optional<MatchedSignal> match =
                    classify(signal);

            if (match.isEmpty()) {

                continue;
            }

            MatchedSignal matched =
                    match.orElseThrow();

            matchedCount++;

            CandidateKey key =
                    new CandidateKey(
                            matched.rule().category(),
                            signal.serviceName()
                    );

            groups.computeIfAbsent(
                    key,
                    ignored -> new ArrayList<>()
            ).add(matched);
        }

        List<Candidate> ranked =
                new ArrayList<>();

        for (
                Map.Entry<CandidateKey, List<MatchedSignal>>
                        group : groups.entrySet()
        ) {

            ranked.add(
                    buildCandidate(
                            request,
                            group.getKey(),
                            group.getValue()
                    )
            );
        }

        ranked.sort(
                Comparator
                        .comparingInt(Candidate::score)
                        .reversed()
                        .thenComparing(Candidate::serviceName)
                        .thenComparing(
                                candidate ->
                                        candidate.category().name()
                        )
        );

        AnalysisStatus status =
                ranked.isEmpty()

                        ? AnalysisStatus.INSUFFICIENT_EVIDENCE

                        : AnalysisStatus.CANDIDATES_FOUND;

        return new AnalysisResult(

                request.incidentId(),

                request.serviceName(),

                request.windowStart(),

                request.windowEnd(),

                request.relatedServices()
                        .stream()
                        .sorted()
                        .toList(),

                status,

                request.logs().size(),

                eligibleCount,

                matchedCount,

                eligibleCount - matchedCount,

                ranked.size(),

                ranked.stream()
                        .limit(MAX_CANDIDATES)
                        .toList()
        );
    }

    private boolean isEligible(
            AnalysisRequest request,
            LogSignal signal
    ) {

        boolean allowedService =
                request.serviceName().equals(
                        signal.serviceName()
                )

                || request.relatedServices().contains(
                        signal.serviceName()
                );

        if (!allowedService) {

            return false;
        }

        boolean relevantSeverity =
                signal.level() == LogLevel.ERROR

                || signal.level() == LogLevel.WARN;

        if (!relevantSeverity) {

            return false;
        }

        return !signal.timestamp().isBefore(
                request.windowStart()
        )

        && signal.timestamp().isBefore(
                request.windowEnd()
        );
    }

    private Optional<MatchedSignal> classify(
            LogSignal signal
    ) {

        String normalized =
                signal.message()
                        .toLowerCase(Locale.ROOT);

        for (Rule rule : RULES) {

            for (String indicator : rule.indicators()) {

                if (normalized.contains(indicator)) {

                    return Optional.of(
                            new MatchedSignal(
                                    signal,
                                    rule,
                                    indicator
                            )
                    );
                }
            }
        }

        return Optional.empty();
    }

    private Candidate buildCandidate(
            AnalysisRequest request,
            CandidateKey key,
            List<MatchedSignal> matches
    ) {

        matches.sort(
                Comparator
                        .comparing(
                                (MatchedSignal match) ->
                                        match.signal().timestamp()
                        )
                        .thenComparing(
                                match ->
                                        match.signal().logId()
                        )
        );

        Rule rule =
                matches.getFirst()
                        .rule();

        int supportingCount =
                matches.size();

        int errorCount = 0;

        int warningCount = 0;

        for (MatchedSignal match : matches) {

            if (
                    match.signal().level()
                    == LogLevel.ERROR
            ) {

                errorCount++;

            } else {

                warningCount++;
            }
        }

        int score =
                calculateScore(
                        request,
                        key,
                        rule,
                        supportingCount,
                        errorCount,
                        warningCount
                );

        List<Evidence> evidence =
                matches.stream()

                        .limit(MAX_EVIDENCE_PER_CANDIDATE)

                        .map(
                                match -> new Evidence(

                                        match.signal().logId(),

                                        match.signal().level(),

                                        match.signal().timestamp(),

                                        match.indicator()
                                )
                        )
                        .toList();

        return new Candidate(

                key.category(),

                key.serviceName(),

                rule.title(),

                score,

                supportingCount,

                errorCount,

                warningCount,

                matches.getFirst()
                        .signal()
                        .timestamp(),

                matches.getLast()
                        .signal()
                        .timestamp(),

                evidence,

                rule.investigationSteps()
        );
    }

    private int calculateScore(
            AnalysisRequest request,
            CandidateKey key,
            Rule rule,
            int supportingCount,
            int errorCount,
            int warningCount
    ) {

        int supportingScore =
                Math.min(
                        40,
                        supportingCount * 8
                );

        int specificityScore =
                rule.specificityScore();

        int severityScore =
                (int) Math.round(

                        (
                                errorCount * 20.0
                                + warningCount * 10.0
                        )
                        / supportingCount
                );

        int relevanceScore =
                request.serviceName().equals(
                        key.serviceName()
                )

                        ? 10

                        : 0;

        return Math.min(

                100,

                supportingScore
                        + specificityScore
                        + severityScore
                        + relevanceScore
        );
    }

    private record Rule(

            CauseCategory category,

            String title,

            int specificityScore,

            List<String> indicators,

            List<String> investigationSteps

    ) {
    }

    private record CandidateKey(

            CauseCategory category,

            String serviceName

    ) {
    }

    private record MatchedSignal(

            LogSignal signal,

            Rule rule,

            String indicator

    ) {
    }
}
