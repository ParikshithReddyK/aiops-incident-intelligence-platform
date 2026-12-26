package com.aiops.incidentplatform.ml.config;

import com.aiops.incidentplatform.common.metrics.AiopsMetrics;
import com.aiops.incidentplatform.ml.client.MlServiceClient;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import org.springframework.boot.context.properties.EnableConfigurationProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MlServiceProperties.class)
public class MlServiceConfiguration {

    private final AiopsMetrics metrics;

    public MlServiceConfiguration() {

        this.metrics =
                AiopsMetrics.disabled();
    }

    @Autowired
    public MlServiceConfiguration(
            ObjectProvider<AiopsMetrics> metricsProvider
    ) {

        this.metrics =
                metricsProvider.getIfAvailable(
                        AiopsMetrics::disabled
                );
    }

    @Bean(destroyMethod = "close")
    public HttpClient mlServiceHttpClient(
            MlServiceProperties properties
    ) {

        return HttpClient.newBuilder()

                .connectTimeout(
                        properties.connectTimeout()
                )

                .followRedirects(
                        HttpClient.Redirect.NEVER
                )

                .build();
    }

    @Bean
    public MlServiceClient mlServiceClient(
            MlServiceProperties properties,

            @Qualifier("mlServiceHttpClient")
            HttpClient httpClient
    ) {

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(
                        httpClient
                );

        requestFactory.setReadTimeout(
                properties.readTimeout()
        );

        RestClient restClient =
                RestClient.builder()

                        .baseUrl(
                                properties.url().toString()
                        )

                        .requestFactory(
                                requestFactory
                        )

                        .build();

        return new MlServiceClient(
                restClient,
                metrics
        );
    }
}
