
# API Reference

## Base URL

http://localhost:8080

## Log Ingestion

POST /api/v1/logs

Content-Type: application/json

### Request Fields

| Field | Type | Required | Description |
|---|---|---|---|
| serviceName | String | Yes | Source application, max 100 characters |
| level | Enum | Yes | TRACE, DEBUG, INFO, WARN, ERROR |
| message | String | Yes | Log content, max 10000 characters |
| timestamp | ISO-8601 | Yes | Original event timestamp |

### Response

HTTP 201 Created

The response contains the submitted log fields,
a generated UUID, and the server-side receivedAt timestamp.

## Log Retrieval

| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/logs | Retrieve all logs |
| GET | /api/v1/logs/{id} | Retrieve a specific log |

### Optional Query Parameters

- level: Filter by log level.
- serviceName: Filter by source application.

Both filters can be combined.

Results are sorted by ingestion time in descending order.
Filtering is case-sensitive.

## Error Responses

| HTTP Status | Error Code |
|---|---|
| 400 | VALIDATION_FAILED |
| 400 | INVALID_REQUEST_BODY |
| 400 | INVALID_PARAMETER |
| 404 | LOG_NOT_FOUND |

Handled errors return the following fields:

- timestamp
- status
- code
- message
- path
- errors

Field-level validation failures include details in
the errors object.

## Health Endpoints

- GET /actuator/health
- GET /actuator/health/liveness
- GET /actuator/health/readiness

## Current Limitations

- Logs are stored in memory.
- Stored records are lost after application restart.
- Pagination and retention policies are not implemented.
- Authentication and authorization are not implemented.
- Unexpected server errors use default Spring handling.
- The application is intended for local development only.

PostgreSQL persistence will be introduced in a subsequent phase.

Last updated: December 5, 2026
