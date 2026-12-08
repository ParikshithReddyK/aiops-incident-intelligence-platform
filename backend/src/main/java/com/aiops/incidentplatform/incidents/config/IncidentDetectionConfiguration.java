
package com.aiops.incidentplatform.incidents.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(
        IncidentDetectionProperties.class
)
public class IncidentDetectionConfiguration {
}
