
# PostgreSQL Database Setup

## Configuration

| Property | Value |
|---|---|
| Database | PostgreSQL 17 |
| Database name | aiops_db |
| Database user | aiops_user |
| Host | 127.0.0.1 |
| Host port | 5433 |
| Container port | 5432 |
| Storage | Docker named volume |

## Prerequisites

- Docker
- Docker Compose

## Environment Setup

Copy .env.example to .env and configure a strong local
database password.

Never commit the actual .env file.

## Start PostgreSQL

    docker compose up -d

## Verify Container Health

    docker compose ps

## View Database Logs

    docker compose logs --tail=30 postgres

## Connect to the Database

    docker compose exec postgres psql -U aiops_user -d aiops_db

Disable the interactive pager:

    \pset pager off

Verify database connectivity:

    SELECT current_database();
    SELECT current_user();

## Stop PostgreSQL

    docker compose stop

## Data Persistence

PostgreSQL data is stored in a Docker named volume.
Stopping or recreating the container preserves the data
as long as the volume is retained.

Do not delete the volume unless a database reset is intended.

## Security

- Database access is restricted to the local machine.
- Credentials are excluded from version control.
- This configuration is intended for local development.

## Verification

The local environment was verified using PostgreSQL 17.12
with successful SQL connectivity and a healthy container.

Last updated: December 6, 2026
