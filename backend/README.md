# Backend

This folder contains the server side system.

## Structure

- `api/` HTTP API entrypoint and business logic
- `database/` schema, migrations, seeds
- `services/` supporting services (vision, streaming, notifications, etc)
- `deploy/` docker compose, reverse proxy, scripts

## Local dev

Recommended local setup:
- run database via docker compose in `backend/deploy/`
- run API locally from `backend/api/`

See `backend/deploy/docker-compose.yml`
