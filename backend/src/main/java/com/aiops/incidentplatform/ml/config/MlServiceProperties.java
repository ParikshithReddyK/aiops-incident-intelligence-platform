package com.aiops.incidentplatform.ml.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;

@ConfigurationProperties(prefix = "aiops.ml")
public record MlServiceProperties(

        @DefaultValue("http://127.0.0.1:8000")
        URI url,

        @DefaultValue("2s")
        Duration connectTimeout,

        @DefaultValue("10s")
        Duration readTimeout

) {

    public MlServiceProperties {

        Objects.requireNonNull(url, "ML service URL is required");

        String scheme = url.getScheme();

        if (
                scheme == null
                || !(
                    scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https")
                )
                || url.getHost() == null
        ) {
            throw new IllegalArgumentException(
                    "ML service URL must be an absolute HTTP or HTTPS URL"
            );
        }

        if (
                url.getUserInfo() != null
                || url.getQuery() != null
                || url.getFragment() != null
        ) {
            throw new IllegalArgumentException(
                    "ML service URL must not contain credentials, query parameters, or fragments"
            );
        }

        String path = url.getPath();

        if (
                path != null
                && !path.isEmpty()
                && !path.equals("/")
        ) {
            throw new IllegalArgumentException(
                    "ML service URL must not contain a resource path"
            );
        }

        validateTimeout(
                connectTimeout,
                "Connection timeout"
        );

        validateTimeout(
                readTimeout,
                "Read timeout"
        );
    }

    private static void validateTimeout(
            Duration timeout,
            String name
    ) {

        if (
                timeout == null
                || timeout.compareTo(Duration.ofMillis(1)) < 0
        ) {
            throw new IllegalArgumentException(
                    name + " must be at least one millisecond"
            );
        }
    }
}
