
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


## Paginated Log Retrieval

GET /api/v1/logs/page

Retrieves log events using database-level pagination,
sorting and optional filters.

### Query Parameters

| Parameter | Type | Default | Description |
|---|---|---|---|
| page | Integer | 0 | Zero-based page number |
| size | Integer | 20 | Page size between 1 and 100 |
| sortBy | String | receivedAt | Sorting field |
| direction | String | DESC | ASC or DESC |
| level | String | None | Log level filter |
| serviceName | String | None | Exact service name filter |
| from | ISO-8601 | None | Inclusive event timestamp |
| to | ISO-8601 | None | Exclusive event timestamp |

### Supported Sorting Fields

- receivedAt
- timestamp
- serviceName
- level

UUID is used as the secondary sorting field to ensure
deterministic ordering when primary sort values match.

### Example Request

GET /api/v1/logs/page?page=0&size=20&level=ERROR

### Example Response

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true
}
```

### Time-Range Filtering

Time-range filters operate on the original event timestamp,
not the received timestamp.

The lower boundary is inclusive and the upper boundary
is exclusive.

Timestamps must use ISO-8601 format and must not exceed
microsecond precision.

Either timestamp may be omitted.

When both timestamps are provided, from must be before to.

### Validation

Invalid pagination, sorting or time-range parameters return
HTTP 400 with the INVALID_LOG_QUERY error code.

Invalid parameter types return HTTP 400 with the
INVALID_PARAMETER error code.

Requests for pages beyond the available results return
HTTP 200 with empty content and pagination metadata.

### Implementation

- Spring Data JPA Page and Pageable
- Dynamic JPA Specifications
- PostgreSQL database-level filtering and sorting
- Indexed event timestamp queries
- Testcontainers integration testing

### Backward Compatibility

The existing GET /api/v1/logs endpoint continues to
return a JSON array.

New integrations should prefer the paginated endpoint.


## Current Limitations

## Data Persistence

Log events are persisted in PostgreSQL using Spring Data JPA.

Database schema changes are managed through Flyway.

Stored logs survive application restarts.

Timestamps are normalized to microsecond precision.

Filtering and sorting are performed at the database level.
- Pagination and retention policies are not implemented.
- Authentication and authorization are not implemented.
- Unexpected server errors use default Spring handling.
- The application is intended for local development only.



## Incident Retrieval APIs

### Retrieve Incidents

GET /api/v1/incidents

Supported query parameters:

| Parameter | Default | Description |
|---|---|---|
| status | None | OPEN, ACKNOWLEDGED, RESOLVED |
| severity | None | LOW, MEDIUM, HIGH, CRITICAL |
| serviceName | None | Exact service name |
| page | 0 | Zero-based page number |
| size | 20 | Page size between 1 and 100 |

Results are sorted by detection time descending,
with UUID as the secondary sorting field.

All filters are optional and may be combined.

### Retrieve Incident by ID

GET /api/v1/incidents/{id}

Returns the incident details, including severity,
status, detection rule, event count and detection window.

### Error Handling

- HTTP 404: INCIDENT_NOT_FOUND
- HTTP 400: INVALID_INCIDENT_QUERY
- HTTP 400: INVALID_PARAMETER

Incident retrieval uses Spring Data JPA Specifications
and database-level pagination.


## Incident Lifecycle Management

### Acknowledge Incident

PATCH /api/v1/incidents/{id}/acknowledge

Transitions an incident from OPEN to ACKNOWLEDGED.

### Resolve Incident

PATCH /api/v1/incidents/{id}/resolve

Transitions an incident from ACKNOWLEDGED to RESOLVED.

### Lifecycle Rules

OPEN -> ACKNOWLEDGED -> RESOLVED

Only open incidents can be acknowledged.

Only acknowledged incidents can be resolved.

Resolved incidents cannot be reopened in the current
implementation.

### Response Codes

- HTTP 200: Successful transition
- HTTP 400: INVALID_PARAMETER
- HTTP 404: INCIDENT_NOT_FOUND
- HTTP 409: INVALID_INCIDENT_TRANSITION

### Transaction Management

Lifecycle updates execute inside database transactions.

Pessimistic write locks serialize conflicting updates
to the same incident.

Hibernate dirty checking persists successful status
changes.

Authentication, authorization and persistent lifecycle
audit history are pending.

## Incident Lifecycle History

GET /api/v1/incidents/{id}/history

Returns successful lifecycle transitions in their
recorded order.

Each history entry includes:

- History ID
- Incident ID
- Action
- Previous status
- New status
- Transition timestamp

Response codes:

- HTTP 200: History array, possibly empty
- HTTP 400: INVALID_PARAMETER
- HTTP 404: INCIDENT_NOT_FOUND

Rejected lifecycle transitions do not generate history
entries.


## Incident Correlation API

GET /api/v1/incidents/{id}/related

Returns potentially related incidents using service
identity and temporal proximity.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| maxGapMinutes | 10 | Maximum gap between windows, 0-60 minutes |
| page | 0 | Zero-based page number |
| size | 20 | Page size between 1 and 100 |

Results are ordered by window start ascending,
with incident UUID as the secondary sorting field.

The response contains reference incident information,
correlation criteria, related incidents and pagination
metadata.

### Response Codes

- HTTP 200: Correlation results, possibly empty
- HTTP 400: INVALID_INCIDENT_QUERY
- HTTP 400: INVALID_PARAMETER
- HTTP 404: INCIDENT_NOT_FOUND

This is a read-only endpoint that does not modify
incident status or persist correlation relationships.




Last updated: December 5, 2026
