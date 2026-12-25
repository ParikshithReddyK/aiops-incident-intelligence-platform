package com.aiops.incidentplatform.incidents.rca;

import com.aiops.incidentplatform.incidents.correlation.IncidentCorrelationResponse;
import com.aiops.incidentplatform.incidents.correlation.IncidentCorrelationService;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.springframework.data.domain.PageRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.aiops.incidentplatform.incidents.rca.RootCauseModels.*;

@Service
public class RootCauseAnalysisService {

    private static final int CORRELATION_GAP_MINUTES = 10;

    private static final int CORRELATION_PAGE_SIZE = 20;

    private static final List<LogLevel> RELEVANT_LEVELS =
            List.of(
                    LogLevel.ERROR,
                    LogLevel.WARN
            );

    private final IncidentCorrelationService correlationService;

    private final LogEventRepository logRepository;

    private final RootCauseRankingEngine rankingEngine;

    public RootCauseAnalysisService(

            IncidentCorrelationService correlationService,

            LogEventRepository logRepository,

            RootCauseRankingEngine rankingEngine

    ) {

        this.correlationService =
                correlationService;

        this.logRepository =
                logRepository;

        this.rankingEngine =
                rankingEngine;
    }

    @Transactional(readOnly = true)
    public RootCauseAnalysisResponse analyze(
            UUID incidentId
    ) {

        IncidentCorrelationResponse correlation =
                correlationService.findRelatedIncidents(

                        incidentId,

                        CORRELATION_GAP_MINUTES,

                        0,

                        CORRELATION_PAGE_SIZE
                );

        List<LogEventEntity> collectedLogs =
                logRepository.findLogEventsForRootCauseAnalysis(

                        correlation.serviceName(),

                        RELEVANT_LEVELS,

                        correlation.windowStart(),

                        correlation.windowEnd(),

                        PageRequest.of(
                                0,
                                MAX_LOG_SIGNALS + 1
                        )
                );

        if (collectedLogs.size() > MAX_LOG_SIGNALS) {

            return new RootCauseAnalysisResponse(

                    correlation.incidentId(),

                    correlation.serviceName(),

                    correlation.windowStart(),

                    correlation.windowEnd(),

                    RootCauseAnalysisResponse.AnalysisScope
                            .TARGET_SERVICE_INCIDENT_WINDOW,

                    RootCauseAnalysisResponse.LogCollectionStatus
                            .LIMIT_EXCEEDED,

                    collectedLogs.size(),

                    MAX_LOG_SIGNALS,

                    correlation,

                    null
            );
        }

        List<LogSignal> signals =
                collectedLogs.stream()

                        .map(this::toLogSignal)

                        .toList();

        AnalysisRequest request =
                new AnalysisRequest(

                        correlation.incidentId(),

                        correlation.serviceName(),

                        correlation.windowStart(),

                        correlation.windowEnd(),

                        Set.of(),

                        signals
                );

        AnalysisResult analysis =
                rankingEngine.analyze(
                        request
                );

        return new RootCauseAnalysisResponse(

                correlation.incidentId(),

                correlation.serviceName(),

                correlation.windowStart(),

                correlation.windowEnd(),

                RootCauseAnalysisResponse.AnalysisScope
                        .TARGET_SERVICE_INCIDENT_WINDOW,

                RootCauseAnalysisResponse.LogCollectionStatus
                        .COMPLETE,

                collectedLogs.size(),

                MAX_LOG_SIGNALS,

                correlation,

                analysis
        );
    }

    private LogSignal toLogSignal(
            LogEventEntity entity
    ) {

        return new LogSignal(

                entity.getId(),

                entity.getServiceName(),

                entity.getLevel(),

                entity.getMessage(),

                entity.getTimestamp()
        );
    }
}
