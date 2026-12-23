package com.aiops.incidentplatform.ml.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(
        MlAnalysisProperties.class
)
public class MlAnalysisConfiguration {
}
