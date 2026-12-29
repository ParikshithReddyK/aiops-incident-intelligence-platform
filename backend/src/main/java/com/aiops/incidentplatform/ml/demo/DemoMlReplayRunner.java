package com.aiops.incidentplatform.ml.demo;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;
import com.aiops.incidentplatform.ml.analysis.MlHybridModels;
import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Explicit local-development replay; no web endpoint or ordinary scheduling.
 * Analyze a single synthetic payment service, not every active service.
 */
@Component
@Profile("demo-replay")
public class DemoMlReplayRunner implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(DemoMlReplayRunner.class);
    private static final Pattern DEMO_SERVICE =
            Pattern.compile("demo-[a-z0-9][a-z0-9-]{0,31}-payment-service");
    private static final Pattern LOCAL_DATABASE =
            Pattern.compile("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]{1,5}/aiops_db");

    private final MlAnomalyAnalysisService analysisService;
    private final MlIncidentService incidentService;
    private final MlAnalysisProperties analysisProperties;
    private final MlHybridProperties hybridProperties;
    private final Environment environment;

    public DemoMlReplayRunner(
            MlAnomalyAnalysisService analysisService,
            MlIncidentService incidentService,
            MlAnalysisProperties analysisProperties,
            MlHybridProperties hybridProperties,
            Environment environment
    ) {
        this.analysisService = analysisService;
        this.incidentService = incidentService;
        this.analysisProperties = analysisProperties;
        this.hybridProperties = hybridProperties;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        validateEnvironment();
        String service = requiredOption(args, "aiops.demo.service");
        Instant windowEnd = Instant.parse(requiredOption(args, "aiops.demo.window-end"));

        if (!DEMO_SERVICE.matcher(service).matches()) {
            throw new IllegalArgumentException("Only synthetic demo payment services may be replayed");
        }
        if (windowEnd.getNano() != 0
                || Math.floorMod(windowEnd.getEpochSecond(), 300) != 0
                || windowEnd.isAfter(Instant.now())) {
            throw new IllegalArgumentException("Demo window must be a completed five-minute boundary");
        }

        MlAnalysisModels.ServiceResult result =
                analysisService.analyzeCompletedServiceWindow(service, windowEnd);
        MlHybridModels.Assessment hybrid = result.hybridAssessment();

        if (hybrid == null
                || hybrid.mode() != MlHybridProperties.Mode.HYBRID
                || result.outcome() != MlAnalysisModels.Outcome.ASSESSED
                || result.assessment() == null
                || hybrid.model().prediction() == null) {
            throw new IllegalStateException("Demo requires successful statistical and model assessments");
        }
        if (!service.equals(result.serviceName())
                || !service.equals(hybrid.current().serviceName())
                || !windowEnd.equals(hybrid.current().windowEnd())
                || !windowEnd.minusSeconds(300).equals(hybrid.current().windowStart())) {
            throw new IllegalStateException("Demo assessment observation does not match the request");
        }

        MlModelApi.PredictionResponse prediction = hybrid.model().prediction();
        log.info(
                "Demo assessment service={} windowEnd={} statistical={} model={} score={} threshold={} trigger={}",
                service, windowEnd, hybrid.statisticalStatus(), hybrid.model().status(),
                prediction.anomalyScore(), prediction.threshold(), hybrid.trigger()
        );

        if (!hybrid.isAnomaly()) {
            throw new IllegalStateException("No anomaly was flagged; no incident will be written");
        }

        MlIncidentModels.WriteResult write =
                incidentService.persistHybridIfAnomalous(result, Instant.now());
        if (write.outcome() != MlIncidentModels.WriteOutcome.CREATED
                && write.outcome() != MlIncidentModels.WriteOutcome.DUPLICATE) {
            throw new IllegalStateException("Unexpected demo persistence outcome: " + write.outcome());
        }
        log.info("DEMO_REPLAY_RESULT outcome={} incidentId={} service={} windowEnd={}",
                write.outcome(), write.incidentId(), service, windowEnd);
    }

    private void validateEnvironment() {
        String webType = environment.getProperty("spring.main.web-application-type", "");
        String database = environment.getProperty("spring.datasource.url", "");
        boolean ruleScheduling = environment.getProperty(
                "aiops.detection.scheduling-enabled", Boolean.class, false);
        boolean mlScheduling = environment.getProperty(
                "aiops.ml.analysis.scheduling-enabled", Boolean.class, false);

        if (!"none".equalsIgnoreCase(webType)
                || !LOCAL_DATABASE.matcher(database).matches()
                || ruleScheduling || mlScheduling
                || analysisProperties.windowMinutes() != 5
                || hybridProperties.mode() != MlHybridProperties.Mode.HYBRID) {
            throw new IllegalStateException(
                    "Demo replay requires non-web mode, local aiops_db, disabled schedulers, "
                    + "five-minute windows and HYBRID mode");
        }
    }

    private String requiredOption(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.size() != 1 || values.getFirst().isBlank()) {
            throw new IllegalArgumentException("Exactly one --" + name + " value is required");
        }
        return values.getFirst();
    }
}
