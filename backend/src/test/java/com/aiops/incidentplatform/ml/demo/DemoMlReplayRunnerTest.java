package com.aiops.incidentplatform.ml.demo;

import com.aiops.incidentplatform.ml.analysis.MlAnalysisModels;
import com.aiops.incidentplatform.ml.analysis.MlAnomalyAnalysisService;
import com.aiops.incidentplatform.ml.analysis.MlHybridModels;
import com.aiops.incidentplatform.ml.config.MlAnalysisProperties;
import com.aiops.incidentplatform.ml.config.MlHybridProperties;
import com.aiops.incidentplatform.ml.dto.MlApi;
import com.aiops.incidentplatform.ml.dto.MlModelApi;
import com.aiops.incidentplatform.ml.incident.MlIncidentModels;
import com.aiops.incidentplatform.ml.incident.MlIncidentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DemoMlReplayRunnerTest {

    private static final String SERVICE = "demo-test-payment-service";
    private static final Instant END = Instant.parse("2026-12-01T12:00:00Z");

    private MlAnomalyAnalysisService analysis;
    private MlIncidentService incidents;
    private MockEnvironment environment;
    private DemoMlReplayRunner runner;

    @BeforeEach
    void setup() {
        analysis = mock(MlAnomalyAnalysisService.class);
        incidents = mock(MlIncidentService.class);
        environment = new MockEnvironment()
                .withProperty("spring.main.web-application-type", "none")
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5433/aiops_db")
                .withProperty("aiops.detection.scheduling-enabled", "false")
                .withProperty("aiops.ml.analysis.scheduling-enabled", "false");
        runner = new DemoMlReplayRunner(
                analysis, incidents,
                new MlAnalysisProperties(5, 5, 5000, 10000, 25),
                new MlHybridProperties(MlHybridProperties.Mode.HYBRID),
                environment
        );
    }

    private DefaultApplicationArguments arguments(String service, String end) {
        return new DefaultApplicationArguments(
                "--aiops.demo.service=" + service,
                "--aiops.demo.window-end=" + end
        );
    }

    private MlAnalysisModels.ServiceResult assessment(boolean anomaly, boolean modelAvailable) {
        MlAnalysisModels.ServiceResult result = mock(MlAnalysisModels.ServiceResult.class);
        MlHybridModels.Assessment hybrid = mock(MlHybridModels.Assessment.class);
        MlHybridModels.ModelAssessment model = mock(MlHybridModels.ModelAssessment.class);
        MlApi.FeatureVector current = mock(MlApi.FeatureVector.class);
        when(result.serviceName()).thenReturn(SERVICE);
        when(result.outcome()).thenReturn(MlAnalysisModels.Outcome.ASSESSED);
        MlApi.AnomalyDetectionResponse statistical = mock(MlApi.AnomalyDetectionResponse.class);
        when(result.assessment()).thenReturn(statistical);
        when(result.hybridAssessment()).thenReturn(hybrid);
        when(hybrid.mode()).thenReturn(MlHybridProperties.Mode.HYBRID);
        when(hybrid.current()).thenReturn(current);
        when(current.serviceName()).thenReturn(SERVICE);
        when(current.windowEnd()).thenReturn(END);
        when(current.windowStart()).thenReturn(END.minusSeconds(300));
        when(hybrid.model()).thenReturn(model);
        when(hybrid.isAnomaly()).thenReturn(anomaly);
        if (modelAvailable) {
            MlModelApi.PredictionResponse prediction = mock(MlModelApi.PredictionResponse.class);
            when(prediction.anomalyScore()).thenReturn(0.72);
            when(prediction.threshold()).thenReturn(0.55);
            when(model.prediction()).thenReturn(prediction);
        }
        when(analysis.analyzeCompletedServiceWindow(SERVICE, END)).thenReturn(result);
        return result;
    }

    @Test
    void createsIncidentForOnlyRequestedServiceAndWindow() {
        MlAnalysisModels.ServiceResult result = assessment(true, true);
        when(incidents.persistHybridIfAnomalous(eq(result), any(Instant.class)))
                .thenReturn(new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.CREATED, UUID.randomUUID()));
        runner.run(arguments(SERVICE, END.toString()));
        verify(analysis).analyzeCompletedServiceWindow(SERVICE, END);
        verify(incidents).persistHybridIfAnomalous(eq(result), any(Instant.class));
        verifyNoMoreInteractions(analysis, incidents);
    }

    @Test
    void acceptsExistingIncidentDuplicateOutcome() {
        MlAnalysisModels.ServiceResult result = assessment(true, true);
        when(incidents.persistHybridIfAnomalous(eq(result), any(Instant.class)))
                .thenReturn(new MlIncidentModels.WriteResult(
                        MlIncidentModels.WriteOutcome.DUPLICATE, null));
        runner.run(arguments(SERVICE, END.toString()));
        verify(incidents).persistHybridIfAnomalous(eq(result), any(Instant.class));
    }

    @Test
    void rejectsNonDemoService() {
        assertThrows(IllegalArgumentException.class,
                () -> runner.run(arguments("payment-service", END.toString())));
        verifyNoInteractions(analysis, incidents);
    }

    @Test
    void rejectsUnalignedWindow() {
        assertThrows(IllegalArgumentException.class,
                () -> runner.run(arguments(SERVICE, END.plusSeconds(1).toString())));
        verifyNoInteractions(analysis, incidents);
    }

    @Test
    void rejectsEnabledScheduler() {
        environment.withProperty("aiops.ml.analysis.scheduling-enabled", "true");
        assertThrows(IllegalStateException.class, () -> runner.run(arguments(SERVICE, END.toString())));
        verifyNoInteractions(analysis, incidents);
    }

    @Test
    void rejectsNonLocalDatabaseAndWebMode() {
        environment.withProperty("spring.datasource.url", "jdbc:postgresql://db.example.com:5432/aiops_db");
        assertThrows(IllegalStateException.class, () -> runner.run(arguments(SERVICE, END.toString())));
        environment.withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5433/aiops_db");
        environment.withProperty("spring.main.web-application-type", "servlet");
        assertThrows(IllegalStateException.class, () -> runner.run(arguments(SERVICE, END.toString())));
        verifyNoInteractions(analysis, incidents);
    }

    @Test
    void refusesToPersistWithoutActualModelPrediction() {
        assessment(true, false);
        assertThrows(IllegalStateException.class, () -> runner.run(arguments(SERVICE, END.toString())));
        verifyNoInteractions(incidents);
    }

    @Test
    void refusesToInventAnomalyForNormalAssessment() {
        assessment(false, true);
        assertThrows(IllegalStateException.class, () -> runner.run(arguments(SERVICE, END.toString())));
        verifyNoInteractions(incidents);
    }
}
