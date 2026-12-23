# Machine Learning Service Integration

## Overview

The AIOps backend communicates with the independent Python
intelligence service using a synchronous Spring RestClient.

The Python service provides feature extraction and
statistical anomaly detection capabilities.

## API Contracts

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | /health | Service health |
| POST | /api/v1/features/extract | Log feature extraction |
| POST | /api/v1/anomalies/detect | Statistical anomaly detection |

Java records provide typed request and response contracts.

## Configuration

| Property | Default |
|----------|---------|
| aiops.ml.url | http://127.0.0.1:8000 |
| aiops.ml.connect-timeout | 2s |
| aiops.ml.read-timeout | 10s |

Configuration can be overridden through Spring Boot
externalized configuration.

Example application properties:

    aiops.ml.url=http://localhost:8000
    aiops.ml.connect-timeout=2s
    aiops.ml.read-timeout=10s

## Failure Handling

The HTTP client distinguishes between:

- HTTP_ERROR: The remote service returned a non-success status.
- UNAVAILABLE: A network or timeout failure occurred.
- PROTOCOL_ERROR: The request or response could not be
  processed, or the response was empty.

Remote response bodies are not included in exception messages.

Redirects are not followed automatically.

## Lifecycle

The HTTP client is registered as a Spring bean.

Backend startup does not require an active Python service.
Remote communication occurs only when a client method is invoked.

## Testing

The client is tested using a mock HTTP server.

Configuration tests cover default values, external settings,
invalid service URLs and invalid timeout values.

## Current Limitations

- Automated historical feature collection is not implemented.
- Anomaly-based incident creation is not implemented.
- Automatic retries and circuit breakers are not implemented.
- Service-to-service authentication is not implemented.
- Detection accuracy requires evaluation with realistic workloads.

These capabilities will be introduced incrementally.
