# Configuration Reference

All configuration is in `src/main/resources/application*.yml`. Secrets and anything environment-specific come from **environment variables**. Nothing is read from a `.env` file automatically; see [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md#2-clone-and-configure).

| File | Loaded when | Purpose |
|------|-------------|---------|
| `application.yml` | always | Shared defaults: RabbitMQ, Redis, email, tenant domain, actuator, resilience4j. |
| `application-dev.yml` | `SPRING_PROFILES_ACTIVE=dev` | Local Postgres, Hibernate `create-drop`, Flyway **off**, Docker Compose integration, dev seeder, `X-Tenant-ID` header, no subscription gating. |
| `application-staging.yml` | `staging` | Postgres from `DATABASE_URL`, `ddl-auto: validate`, Flyway on. |
| `application-prod.yml` | `prod` | `ddl-auto: validate`, Flyway on, tuned Hikari and Tomcat, actuator bound to `127.0.0.1:9090`, Resend email. |
| `application-test.yml` | `test` | H2 in PostgreSQL mode. The current test suite doesn't use it; it overrides properties in `src/test/resources/application.properties` and uses Testcontainers. |

Spring's relaxed binding also lets **any** property be set from the environment: `spring.datasource.url` becomes `SPRING_DATASOURCE_URL`, `jwt.signing-key` becomes `JWT_SIGNING_KEY`, and so on. The tables list only the variables the YAML files reference by name.

Columns: **Req.** = required (✔) or optional (—). **dev / staging / prod** = which profiles use the variable.

## Core

| Variable | Req. | dev | staging | prod | Default | Notes |
|----------|:----:|:---:|:-------:|:----:|---------|-------|
| `SPRING_PROFILES_ACTIVE` | ✔ | ✔ | ✔ | ✔ | none | `dev`, `staging` or `prod`. |
| `PLATFORM_API_KEY` | ✔ | — | ✔ | ✔ | dev: `dev-platform-key-change-in-prod` | Value of the `X-Platform-Key` header that `/api/platform/**` requires. Without it, prod fails at startup. |
| `TENANT_BASE_DOMAIN` | — | — | — | — | `ourcompany.com` | Base domain for subdomain tenant resolution. Dev and staging/prod hard-code their own (`localhost`, `staging.ourcompany.com`, `ourcompany.com`). **Set the real domain in staging and prod.** |
| `FRONTEND_URL` | — | ✔ | ✔ | ✔ | `http://localhost:3000` | Allowed CORS origin in staging and prod (plus `*.psyllabus.io` / `*.staging.psyllabus.io`). Login links in emails don't use it: they're built as `https://<subdomain>.<TENANT_BASE_DOMAIN>`. |

## Database (PostgreSQL)

| Variable | Req. | dev | staging | prod | Notes |
|----------|:----:|:---:|:-------:|:----:|-------|
| `DEV_DB_URL` | — | ✔ | | | Default `jdbc:postgresql://localhost:5432/psyllabus_dev?prepareThreshold=0`. When Spring starts the Docker Compose services itself, it connects to them directly and this value is overridden. |
| `DEV_DB_USERNAME` | ✔ | ✔ | | | `postgres` for `compose.yaml`. The dev password is fixed at `postgres` in `application-dev.yml`. |
| `DOCKER_DB_PASSWORD` | — | compose | | | Password the compose Postgres container is created with. Default `postgres`. |
| `DATABASE_URL` | ✔ | | ✔ | | JDBC URL. |
| `DB_USERNAME` | ✔ | | ✔ | | |
| `BD_PASSWORD` | ✔ | | ✔ | | Spelled `BD_` in `application-staging.yml`; keep that spelling or fix the YAML. |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | ✔ | | | ✔ | `application-prod.yml` sets no URL, so prod uses the standard Spring variables. For Neon/PgBouncer, keep `?prepareThreshold=0` on the URL. |

## Redis

| Variable | Req. | dev | staging | prod | Notes |
|----------|:----:|:---:|:-------:|:----:|-------|
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | — | | | | Base defaults `localhost` / `6379` / empty. Dev hard-codes `localhost:6379`. |
| `REDIS_STAGING_CONTAINER_NAME`, `STAGING_REDIS_PASS` | ✔ | | ✔ | | Host and password. |
| `REDIS_PROD_CONTAINER_NAME`, `PROD_REDIS_PASS` | ✔ | | | ✔ | Host and password. `docker-compose.prod.yml` starts a password-protected Redis. |

## RabbitMQ

| Variable | Req. | dev | staging | prod | Notes |
|----------|:----:|:---:|:-------:|:----:|-------|
| `RABBITMQ_USER` / `RABBITMQ_PASS` | — | ✔ | | | Default `admin` / `admin`. They set both the compose broker's credentials and the dev connection. |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` / `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | ✔ | | ✔ | ✔ | Default `localhost` / `5672` / `guest` / `guest`. Set real values outside dev. |

## JWT

| Variable | Req. | Profile | Notes |
|----------|:----:|---------|-------|
| `DEV_SIGNING_KEY` | ✔ | dev | **Base64** of at least 32 random bytes (HS256), e.g. `openssl rand -base64 32`. Signs every access and refresh token. |
| `DEV_JWT_SECRET_KEY` | ✔ | dev | Bound to `jwt.secret-key`. Nothing signs with it today, but the placeholder must resolve. |
| `DEV_JWT_ACCESS_EXPR` / `DEV_JWT_REFRESH_EXPR` | — | dev | Milliseconds. Defaults 24 h / 30 days. |
| `JWT_SIGNING_KEY` / `JWT_SECRET_KEY` | ✔ | staging, prod | As above. Prod hard-codes 1 h access / 7 day refresh. Staging has no `jwt:` block, so set these variables directly. Because the key signs every token, **rotating it logs everyone out**. |

## Email

How sending and routing work is covered in [ARCHITECTURE.md → Email delivery](ARCHITECTURE.md#email-delivery).

| Variable | Req. | Default | Notes |
|----------|:----:|---------|-------|
| `EMAIL_PROVIDER` | — | dev `mailtrap`, prod `resend` | `mailtrap` or `resend`. Startup checks only the selected provider's settings, and fails if any are missing. |
| `TEST_MAILTRAP_USERNAME` / `TEST_MAILTRAP_PASSWORD` | ✔ (mailtrap) | empty | Credentials of a Mailtrap **sandbox** inbox (`sandbox.smtp.mailtrap.io:2525`). Change the host and port with `MAILTRAP_HOST` / `MAILTRAP_PORT`. |
| `RESEND_API_KEY` | ✔ (resend) | empty | Platform Resend API key, used as the SMTP password at `smtp.resend.com:587`. Platform emails (school admin welcome and its confirmation) are sent with it. |
| `MAILTRAP_PROD_HOST` / `_PORT` / `_USERNAME` / `_PASSWORD` | ✔ (prod + mailtrap) | `live.smtp.mailtrap.io:587` | Only when prod uses `EMAIL_PROVIDER=mailtrap`. |
| `RESEND_FROM` | — | `noreply@psyllabus.co.ke` | Platform sender. With Resend, the domain must be verified in the Resend account. |
| `SUPPORT_EMAIL` | — | `support@psyllabus.co.ke` | Shown in templates; also receives support emails. |
| `EMAIL_STAGGER_MS` | — | `10000` | Pause before each SMTP send, to stay under provider rate limits. The test suite uses `0`. |

Schools send **their own** emails (account welcome emails) with a Resend key stored per tenant as the `RESEND_API_KEY` secret (`/api/schools/me/secrets` or `/api/platform/schools/{id}/secrets`). It's not an environment variable.

## Other integrations

| Variable / property | Notes |
|---------------------|-------|
| `AT_USERNAME`, `AT_API_KEY`, `AT_SENDER_ID` | Africa's Talking (SMS). Defaults point at the sandbox. SMS sending is still scaffolding (SM6). |
| `cloudinary.cloud-name` / `cloudinary.api-key` / `cloudinary.api-secret` | File storage. The block is commented out in `application.yml`, and `StorageConfig` creates the Cloudinary bean only when `cloudinary.api-key` is set (`CLOUDINARY_API_KEY`, …). |
| `SENTRY_DSN` | Error tracking. The Sentry starter is on the classpath but sends nothing until you set a DSN (`sentry.dsn` / `SENTRY_DSN`). |
| `ONBOARDING_MAX_ROWS` / `ONBOARDING_MAX_FILE_SIZE` | CSV import limits. Default 500 rows / 5 MB. |
| `DEV_ADMIN_PASS` / `DEV_SCHOOL_ADMIN_PASS` | Dev seeder passwords. Default `PlatformAdmin@123` / `Admin@123`. |
| `GUARDIAN_DEFAULT_PASS` | Legacy property (`platform.default-passwords.guardian`). New guardians get a random temporary password instead. |
| `app.outbox.relay-interval-ms` | How often the outbox relay publishes pending messages. Default 2000. |

## Ports

| Port | Profile | What |
|------|---------|------|
| 8080 | all | HTTP API (`server.port`) |
| 9091 | dev, staging | Actuator: `/actuator/health`, `/prometheus`, `/metrics`, `/flyway`, … |
| 9090 on `127.0.0.1` | prod | Actuator: only `health` and `prometheus` are exposed. If Prometheus runs on the same host, its default port 9090 collides with this. |
