package com.aiops.incidentplatform.ml.analysis;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.exception.MlCollectionLimitException;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class MlHistoricalLogCollector {

    private final LogEventRepository logEventRepository;

    private final MlAnalysisProperties properties;

    public MlHistoricalLogCollector(
            LogEventRepository logEventRepository,
            MlAnalysisProperties properties
    ) {

        this.logEventRepository = logEventRepository;

        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public MlAnalysisModels.Discovery discoverActiveServices(
            Instant windowStart,
            Instant windowEnd
    ) {

        int maximum = properties.maxServicesPerRun();

        List<String> serviceNames =
                logEventRepository.findActiveServiceNamesForMl(
                        windowStart,
                        windowEnd,
                        PageRequest.of(
                                0,
                                maximum + 1
                        )
                );

        boolean limitExceeded =
                serviceNames.size() > maximum;

        List<String> selectedServices =
                serviceNames.stream()
                        .limit(maximum)
                        .toList();

        return new MlAnalysisModels.Discovery(
                selectedServices,
                limitExceeded
        );
    }

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW
    )
    public MlAnalysisModels.WindowSnapshot collect(
            String serviceName,
            Instant windowEnd
    ) {

        Objects.requireNonNull(serviceName);

        Objects.requireNonNull(windowEnd);

        Duration duration =
                properties.windowDuration();

        int numberOfWindows =
                properties.baselineWindows() + 1;

        Instant oldestWindowStart =
                windowEnd.minus(
                        duration.multipliedBy(
                                numberOfWindows
                        )
                );

        /*
         * Retrieve a bounded snapshot of all required
         * historical and current events.
         *
         * One additional row allows us to detect
         * overflow without silently truncating data.
         */
        List<LogEventEntity> events =
                logEventRepository.findLogEventsForMl(
                        serviceName,
                        oldestWindowStart,
                        windowEnd,

                        PageRequest.of(
                                0,
                                properties.maxLogsPerAnalysis() + 1
                        )
                );

        if (
                events.size()
                > properties.maxLogsPerAnalysis()
        ) {

            throw new MlCollectionLimitException(
                    MlCollectionLimitException.LimitType.ANALYSIS
            );
        }

        List<List<MlApi.LogSample>> buckets =
                new ArrayList<>(numberOfWindows);

        for (
                int index = 0;
                index < numberOfWindows;
                index++
        ) {

            buckets.add(
                    new ArrayList<>()
            );
        }

        for (LogEventEntity event : events) {

            long elapsedSeconds =
                    Duration.between(
                            oldestWindowStart,
                            event.getTimestamp()
                    ).getSeconds();

            int windowIndex = Math.toIntExact(
                    Math.floorDiv(
                            elapsedSeconds,
                            duration.getSeconds()
                    )
            );

            List<MlApi.LogSample> bucket =
                    buckets.get(windowIndex);

            if (
                    bucket.size()
                    >= properties.maxLogsPerWindow()
            ) {

                throw new MlCollectionLimitException(
                        MlCollectionLimitException.LimitType.WINDOW
                );
            }

            bucket.add(
                    new MlApi.LogSample(
                            event.getId(),
                            event.getServiceName(),
                            event.getLevel().name(),
                            event.getMessage(),
                            event.getTimestamp(),
                            event.getReceivedAt()
                    )
            );
        }

        List<MlApi.FeatureExtractionRequest> windows =
                new ArrayList<>(numberOfWindows);

        for (
                int index = 0;
                index < numberOfWindows;
                index++
        ) {

            Instant start =
                    oldestWindowStart.plus(
                            duration.multipliedBy(index)
                    );

            Instant end =
                    start.plus(duration);

            windows.add(
                    new MlApi.FeatureExtractionRequest(
                            serviceName,
                            start,
                            end,
                            buckets.get(index)
                    )
            );
        }

        List<MlApi.FeatureExtractionRequest> baseline =
                windows.subList(
                        0,
                        properties.baselineWindows()
                );

        MlApi.FeatureExtractionRequest current =
                windows.getLast();

        return new MlAnalysisModels.WindowSnapshot(
                baseline,
                current
        );
    }
}
