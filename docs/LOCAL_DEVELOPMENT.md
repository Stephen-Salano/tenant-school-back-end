# Local Development

This guide takes a fresh machine to a running API with two seeded demo schools. Expect about 15 minutes, most of it Docker image and Maven downloads.

- [1. Install the prerequisites](#1-install-the-prerequisites)
- [2. Clone and configure](#2-clone-and-configure)
- [3. Start the infrastructure](#3-start-the-infrastructure)
- [4. Run the API](#4-run-the-api)
- [5. Check that it works](#5-check-that-it-works)
- [6. Seeded accounts](#6-seeded-accounts)
- [7. Day-to-day workflow](#7-day-to-day-workflow)
- [8. Troubleshooting](#8-troubleshooting)

---

## 1. Install the prerequisites

| Tool | Version | Notes |
|------|---------|-------|
| JDK | **21** | Temurin or any OpenJDK 21. `java -version` must say 21. |
| Docker Engine + Compose v2 | 24+ | `docker compose version` (with a space) must work. |
| Git | 2.x | |
| Maven | not needed | Use the bundled wrapper `./mvnw` (`mvnw.cmd` on Windows). |
| Mailtrap account | free | Optional, but without one no email is delivered (see step 2). |
| IntelliJ IDEA | optional | Enable annotation processing for Lombok and MapStruct. |

## 2. Clone and configure

```bash
git clone <repository-url> psyllabus-platform-api   # SSH or HTTPS URL of the repository
cd psyllabus-platform-api
cp .env.example .env
```

Edit `.env`:

1. **`DEV_SIGNING_KEY`**: replace it with the output of `openssl rand -base64 32`. The app rejects keys that aren't valid Base64 or are shorter than 256 bits.
2. **`DEV_JWT_SECRET_KEY`**: any long random string.
3. **`TEST_MAILTRAP_USERNAME` / `TEST_MAILTRAP_PASSWORD`**: find these in Mailtrap under *Email Testing → Inboxes → your inbox → SMTP credentials*. A sandbox inbox catches every email, so nothing reaches real people.
   - The app **refuses to start** while these are empty.
   - Placeholder values (for example `x`) let it start, but every send then fails and the message ends up in the `psyllabus.notifications.email.dlq` queue.

Everything else in `.env.example` already matches `compose.yaml`. [CONFIGURATION.md](CONFIGURATION.md) describes every variable.

The app does **not** read `.env` by itself. Export it into the shell that runs Maven:

```bash
set -a; source .env; set +a
```

In IntelliJ, paste the variables into the run configuration (*Run → Edit Configurations → Environment variables*), or use the EnvFile plugin and point it at `.env`. Set the active profile to `dev`.

## 3. Start the infrastructure

```bash
docker compose up -d
docker compose ps        # postgres, redis and rabbitmq should become "healthy"
```

| Service | Address | Login |
|---------|---------|-------|
| PostgreSQL 16 | `localhost:5432`, database `psyllabus_dev` | `postgres` / `postgres` |
| Redis 7 | `localhost:6379` | no password |
| RabbitMQ 3 | `localhost:5672`; management UI at http://localhost:15672 | `admin` / `admin` |
| Prometheus | http://localhost:9090 | none |
| Grafana | http://localhost:3001 (port 3000 is left for the frontend) | `admin` / `admin` |
| Loki | http://localhost:3100 | none |
| Grafana Alloy | http://localhost:12345 (ships `logs/*.log` to Loki) | none |

Only Postgres, Redis and RabbitMQ are required. The other four are the observability stack, which you can skip: `docker compose up -d postgres redis rabbitmq`.

> **Docker Compose integration.** The `dev` profile enables `spring-boot-docker-compose`, so starting the app runs `docker compose up` for you if the containers aren't running yet.
> - If **the app** started the containers, it stops them again when it exits.
> - If **you** started them first, as above, they keep running between restarts. That is usually what you want.
> - In both cases Spring connects to the ports the containers publish.

## 4. Run the API

```bash
set -a; source .env; set +a
./mvnw spring-boot:run
```

The first build downloads dependencies and takes a few minutes. Startup is done when you see:

```
Started PsyllabusPlatformApiApplication in 12.6 seconds
```

Next to it, the log prints a box with all the seeded accounts.

What the `dev` profile does on every start:

- **Hibernate builds the schema** from the entities (`ddl-auto: create-drop`). Flyway is switched off in dev, and **the database is wiped each time the app stops**.
  - To keep data between restarts, or to exercise the real migrations, see [DATABASE.md](DATABASE.md#running-flyway-locally).
- **`DevDataSeeder`** creates the platform admin and two schools, St. Mary's (`stmary`) and Riverside (`riverside`), with their academic years, classes, subjects, staff, students and guardians.
- **Subscription gating is off** (`platform.dev.skip-subscription-check: true`).
- **The `X-Tenant-ID` header is accepted**, so you don't need subdomains locally.

Ports:

| Port | What |
|------|------|
| `8080` | the API |
| `9091` | actuator and metrics |

## 5. Check that it works

```bash
# Swagger UI
open http://localhost:8080/swagger-ui/index.html

# Health of the API and its dependencies.
# Postgres, Redis and RabbitMQ must be UP. The observability services show DOWN
# if you didn't start them, and then the status code is 503 instead of 200.
curl -s http://localhost:8080/api/health

# Log in as the St. Mary's school admin
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' -H 'X-Tenant-ID: stmary' \
  -d '{"username":"admin@stmary.ac.ke","password":"Admin@123"}'

# Log in as the platform admin (separate endpoint plus the platform key)
curl -s -X POST http://localhost:8080/api/platform/auth/login \
  -H 'Content-Type: application/json' -H 'X-Platform-Key: dev-platform-key-change-in-prod' \
  -d '{"username":"platform-admin","password":"PlatformAdmin@123"}'
```

A successful login returns `"success": true` and an `accessToken`, and sets the refresh token as an HttpOnly cookie. Send the access token as `Authorization: Bearer <token>` together with `X-Tenant-ID` on later calls.

There's a Postman collection in `postman/generated/`, and walkthroughs for every role in [MANUAL_TESTING.md](MANUAL_TESTING.md).

## 6. Seeded accounts

Tenant users log in through `POST /api/auth/login` with `X-Tenant-ID: <slug>`. The `username` field accepts a username or an email address, and also a phone number when exactly one account in that school uses it.

| School | Role | Login | Password |
|--------|------|-------|----------|
| — | Platform admin | `platform-admin` (via `/api/platform/auth/login` + `X-Platform-Key`) | `PlatformAdmin@123` |
| `stmary` | School admin | `admin@stmary.ac.ke` | `Admin@123` |
| `stmary` | Teachers | `EMP-0001` … `EMP-0008` | `Teacher@123` |
| `stmary` | Students | `ADM-00001` … `ADM-00012` | `Student@123` |
| `stmary` | Guardians | `john.odhiambo@gmail.com` (phone `0712000001`), … | `Parent@123` |
| `riverside` | School admin | `admin@riverside.ac.ke` | `Admin@123` |
| `riverside` | Teachers | `EMP-R001` … `EMP-R006` | `Teacher@123` |
| `riverside` | Students | `ADM-R0001` … `ADM-R0010` | `Student@123` |
| `riverside` | Guardians | see the startup banner | `Parent@123` |

School admins log in with `"passwordChangeRequired": true`, exactly as a newly provisioned school admin would. Complete the change through `POST /api/auth/reset-required`. You can override the seeded admin passwords with `DEV_ADMIN_PASS` and `DEV_SCHOOL_ADMIN_PASS`.

## 7. Day-to-day workflow

```bash
./mvnw test                   # whole suite; Docker-backed tests are skipped if Docker isn't running
./mvnw test -Dtest=AuthServicePhoneLoginTest
./mvnw clean package          # builds target/platform-api-0.0.1-SNAPSHOT.jar
python3 tools/export_postman_from_source.py   # regenerate the Postman collection after controller changes
```

- **Testcontainers tests:** they start their own throwaway Postgres 16 and leave the compose database alone. Among them, `PsyllabusPlatformApiApplicationTests` and `FlywayUpgradeFromV13Tests` run every Flyway migration and then check the result against the entities.
- **Schema changes:** whenever you change an entity, add a migration as described in [DATABASE.md](DATABASE.md#adding-a-migration). Dev won't notice a missing migration because Hibernate builds the schema there, but staging, production and the tests will.
- **Branching:** branch from `main`, use Conventional Commits, and open a PR against `main`. `main` is protected. See [CONTRIBUTING.MD](../CONTRIBUTING.MD).

## 8. Troubleshooting

| Symptom | Cause / fix |
|---------|-------------|
| `Could not resolve placeholder 'DEV_SIGNING_KEY'` (or another `DEV_*` variable) | `.env` isn't exported into this shell. Run `set -a; source .env; set +a`, or set the variables in the IDE run configuration. |
| `Invalid JWT signing key` | `DEV_SIGNING_KEY` isn't Base64. Regenerate it with `openssl rand -base64 32`. |
| `Email provider 'mailtrap' is missing app.email.mailtrap.username, password` | Fill in `TEST_MAILTRAP_USERNAME` / `TEST_MAILTRAP_PASSWORD`, or use placeholder values (step 2). |
| `Port 5432 is already allocated` | A local Postgres is running. Stop it (`sudo systemctl stop postgresql`) or change the published port in `compose.yaml` and `DEV_DB_URL`. Redis (6379) and RabbitMQ (5672) work the same way. |
| `Cannot connect to the Docker daemon` | Start Docker. On Linux with Docker Desktop installed, `docker context use default` switches to the system daemon. |
| `404` on every tenant call (tenant resolution failed) | Missing or wrong `X-Tenant-ID` header. Use `stmary` or `riverside`. Without the header the tenant is resolved from the `Host` subdomain, which `localhost` doesn't have. |
| `403 Missing X-Platform-Key Header` | Every `/api/platform/**` call needs `X-Platform-Key: $PLATFORM_API_KEY`. |
| Platform admin login says `Invalid credentials` | Log in with the username `platform-admin`, not the email, and use `/api/platform/auth/login`. |
| Emails never arrive | Look at the RabbitMQ UI: messages in `psyllabus.notifications.email.dlq` failed after three attempts, and the app log shows the SMTP error. Also check the 10-second `EMAIL_STAGGER_MS` delay, and whether the tenant has its own Resend key (see [ARCHITECTURE.md](ARCHITECTURE.md#email-delivery)). |
| Data disappeared after a restart | Expected: dev uses `create-drop`. See [DATABASE.md](DATABASE.md#running-flyway-locally). |
| Prometheus target is down | The API must be running. Prometheus scrapes `host.docker.internal:9091/actuator/prometheus`. |
