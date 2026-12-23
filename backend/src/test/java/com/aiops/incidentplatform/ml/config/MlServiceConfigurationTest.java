package com.aiops.incidentplatform.ml.config;

import com.aiops.incidentplatform.ml.client.MlServiceClient;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class MlServiceConfigurationTest {

    @Test
    void shouldLoadDefaultConfiguration() {

        try (
                AnnotationConfigApplicationContext context =
                        new AnnotationConfigApplicationContext(
                                MlServiceConfiguration.class
                        )
        ) {

            MlServiceProperties properties =
                    context.getBean(
                            MlServiceProperties.class
                    );

            assertEquals(
                    URI.create(
                            "http://127.0.0.1:8000"
                    ),
                    properties.url()
            );

            assertEquals(
                    Duration.ofSeconds(2),
                    properties.connectTimeout()
            );

            assertEquals(
                    Duration.ofSeconds(10),
                    properties.readTimeout()
            );

            assertNotNull(
                    context.getBean(
                            MlServiceClient.class
                    )
            );
        }
    }

    @Test
    void shouldSupportExternalConfiguration() {

        try (
                AnnotationConfigApplicationContext context =
                        new AnnotationConfigApplicationContext()
        ) {

            TestPropertySourceUtils
                    .addInlinedPropertiesToEnvironment(
                            context,

                            "aiops.ml.url=http://ml-service:9000",

                            "aiops.ml.connect-timeout=3s",

                            "aiops.ml.read-timeout=15s"
                    );

            context.register(
                    MlServiceConfiguration.class
            );

            context.refresh();

            MlServiceProperties properties =
                    context.getBean(
                            MlServiceProperties.class
                    );

            assertEquals(
                    URI.create(
                            "http://ml-service:9000"
                    ),
                    properties.url()
            );

            assertEquals(
                    Duration.ofSeconds(3),
                    properties.connectTimeout()
            );

            assertEquals(
                    Duration.ofSeconds(15),
                    properties.readTimeout()
            );
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ftp://localhost:8000",
            "/relative-path",
            "http://localhost:8000/api",
            "http://user:password@localhost:8000",
            "http://localhost:8000?debug=true"
    })
    void shouldRejectInvalidServiceUrls(
            String url
    ) {

        assertThrows(
                IllegalArgumentException.class,

                () -> new MlServiceProperties(
                        URI.create(url),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(10)
                )
        );
    }

    @Test
    void shouldRejectZeroConnectionTimeout() {

        assertThrows(
                IllegalArgumentException.class,

                () -> new MlServiceProperties(
                        URI.create(
                                "http://localhost:8000"
                        ),
                        Duration.ZERO,
                        Duration.ofSeconds(10)
                )
        );
    }

    @Test
    void shouldRejectNegativeReadTimeout() {

        assertThrows(
                IllegalArgumentException.class,

                () -> new MlServiceProperties(
                        URI.create(
                                "http://localhost:8000"
                        ),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(-1)
                )
        );
    }
}
