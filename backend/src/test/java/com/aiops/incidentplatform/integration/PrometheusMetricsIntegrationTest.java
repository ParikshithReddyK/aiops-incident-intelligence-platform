package com.aiops.incidentplatform.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.boot.test.web.server.LocalServerPort;

import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;

import org.springframework.context.annotation.Import;

import org.springframework.test.context.ActiveProfiles;

import java.net.URI;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(

        webEnvironment =
                SpringBootTest.WebEnvironment.RANDOM_PORT,

        properties = {

                "aiops.detection.scheduling-enabled=false",

                "aiops.ml.analysis.scheduling-enabled=false"
        }
)

@ActiveProfiles("monitoring")

@AutoConfigureMetrics

@Import(PostgresTestConfiguration.class)

class PrometheusMetricsIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient httpClient =
            HttpClient.newBuilder()

                    .connectTimeout(
                            Duration.ofSeconds(5)
                    )

                    .build();

    @Test
    void shouldExposePrometheusJvmAndDatabaseMetrics()
            throws Exception {

        HttpResponse<String> health =
                request(

                        "/actuator/health",

                        "application/json"
                );

        assertEquals(
                200,
                health.statusCode()
        );

        HttpResponse<String> scrape =
                scrapeMetrics();

        assertEquals(
                200,
                scrape.statusCode()
        );

        String contentType =
                scrape.headers()

                        .firstValue("Content-Type")

                        .orElse("");

        assertTrue(

                contentType.startsWith(
                        "text/plain"
                ),

                "Expected Prometheus text format"
        );

        String metrics =
                scrape.body();

        assertTrue(

                metrics.contains(
                        "jvm_memory_used_bytes"
                ),

                "JVM memory metrics must be available"
        );

        assertTrue(

                metrics.contains(
                        "jvm_threads_live_threads"
                ),

                "JVM thread metrics must be available"
        );

        assertTrue(

                metrics.contains(
                        "process_uptime_seconds"
                ),

                "Process uptime metrics must be available"
        );

        assertTrue(

                metrics.contains(
                        "hikaricp_connections"
                ),

                "Database connection metrics must be available"
        );

        assertTrue(

                metrics.contains(
                        "application=\"incident-platform\""
                ),

                "Application identification tag must be available"
        );
    }

    @Test
    void shouldRecordHttpRequestCountAndLatencyHistogram()
            throws Exception {

        HttpResponse<String> response =
                request(

                        "/api/v1/logs/page?page=0&size=1",

                        "application/json"
                );

        assertEquals(

                200,

                response.statusCode()
        );

        HttpResponse<String> scrape =
                scrapeMetrics();

        assertEquals(

                200,

                scrape.statusCode()
        );

        String metrics =
                scrape.body();

        boolean hasRequestCounter =
                metrics.lines()

                        .anyMatch(
                                line -> line.startsWith(
                                                "http_server_requests_seconds_count{"
                                        )

                                        && line.contains(
                                                "uri=\"/api/v1/logs/page\""
                                        )

                                        && line.contains(
                                                "method=\"GET\""
                                        )

                                        && line.contains(
                                                "status=\"200\""
                                        )
                        );

        assertTrue(

                hasRequestCounter,

                "HTTP request count must include the tested API route"
        );

        boolean hasLatencyBuckets =
                metrics.lines()

                        .anyMatch(
                                line -> line.startsWith(
                                                "http_server_requests_seconds_bucket{"
                                        )

                                        && line.contains(
                                                "uri=\"/api/v1/logs/page\""
                                        )

                                        && line.contains(
                                                "le="
                                        )
                        );

        assertTrue(

                hasLatencyBuckets,

                "HTTP latency histogram buckets must be published"
        );
    }

    @ParameterizedTest

    @ValueSource(strings = {

            "/actuator/env",

            "/actuator/beans",

            "/actuator/configprops",

            "/actuator/loggers",

            "/actuator/metrics"
    })

    void shouldNotExposeUnapprovedActuatorEndpoints(
            String endpoint
    ) throws Exception {

        HttpResponse<String> response =
                request(

                        endpoint,

                        "application/json"
                );

        assertEquals(

                404,

                response.statusCode(),

                "Unexpected exposure of endpoint: " + endpoint
        );
    }

    private HttpResponse<String> scrapeMetrics()
            throws Exception {

        return request(

                "/actuator/prometheus",

                "text/plain"
        );
    }

    private HttpResponse<String> request(

            String path,

            String accept

    ) throws Exception {

        HttpRequest request =
                HttpRequest.newBuilder()

                        .uri(
                                URI.create(
                                        "http://127.0.0.1:"
                                                + port
                                                + path
                                )
                        )

                        .timeout(
                                Duration.ofSeconds(15)
                        )

                        .header(
                                "Accept",
                                accept
                        )

                        .GET()

                        .build();

        return httpClient.send(

                request,

                HttpResponse.BodyHandlers.ofString()
        );
    }
}
