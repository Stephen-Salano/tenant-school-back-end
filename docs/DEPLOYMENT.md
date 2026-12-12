# Deployment

The repository defines **how to build and configure** the service. It does **not** say where it runs: there's no Dockerfile, CI pipeline or infrastructure-as-code. `docker-compose.prod.yml` only starts a password-protected Redis. Whoever takes over hosting should add those pieces and keep this page updated.

## Build

```bash
./mvnw clean verify                 # unit + Testcontainers tests (needs Docker)
./mvnw clean package -DskipTests    # artifact only
# → target/platform-api-0.0.1-SNAPSHOT.jar
```

`spring-boot-docker-compose` is left out of the repackaged jar, so a production jar never tries to start containers.

## Run

```bash
SPRING_PROFILES_ACTIVE=prod java -jar platform-api-0.0.1-SNAPSHOT.jar
```

The process needs Java 21 and network access to PostgreSQL, Redis, RabbitMQ and the SMTP provider.

## Pre-deployment checklist

| # | Item | Why |
|---|------|-----|
| 1 | Every required variable for the profile is set. See [CONFIGURATION.md](CONFIGURATION.md). | Prod fails fast on a missing `PLATFORM_API_KEY`, JWT key, email credentials or datasource. |
| 2 | **Database baselined, if it already exists.** See [DATABASE.md → existing database](DATABASE.md#pointing-flyway-at-an-existing-database). | Flyway refuses a non-empty schema without `flyway_schema_history`, and the app won't start. A brand-new empty database needs nothing: V1 → V21 run on first start. |
| 3 | `JWT_SIGNING_KEY` is a unique, Base64-encoded key of at least 256 bits, kept in a secret store. | It signs every token. If it leaks, anyone can mint tokens. Rotating it logs out every user. |
| 4 | `EMAIL_PROVIDER=resend` (the default) with `RESEND_API_KEY`, and the sender domain verified in Resend. | Platform emails, such as a new school admin's welcome with their temporary password, depend on it. |
| 5 | `TENANT_BASE_DOMAIN` (or the hard-coded `tenant.domain.base` in `application-prod.yml`, currently `ourcompany.com`) set to the real domain. DNS has a wildcard `*.<domain>` record pointing at the API/frontend. | Tenants are resolved from the `Host` subdomain, and email login links are built from it. |
| 6 | `CorsConfig` prod origins updated: `FRONTEND_URL` plus the `*.psyllabus.io` placeholder. | Browsers block the frontend otherwise. |
| 7 | RabbitMQ credentials are not `guest`/`guest`. Someone watches the `*.dlq` queues. | Failed emails and imports end up in the DLQs. |
| 8 | Management port `9090` on `127.0.0.1` is reachable by Prometheus and not public. | Metrics are exposed without authentication. |
| 9 | The `logs/` directory is writable (or ignored) and log shipping is configured. Set `SENTRY_DSN` if you want error tracking. | |
| 10 | Each school that should send its own email has a `RESEND_API_KEY` tenant secret, and email enabled in its channel config. | Without one, account emails are skipped and admins hand over credentials manually. |

## Behaviour that changed in PR #96

Note these in your release notes:

- Email is sent over **SMTP** (Resend or Mailtrap); the Resend SDK is gone. Prod defaults to Resend.
- **New accounts get random temporary passwords.** Default passwords such as the email address, phone number or admission number are no longer used. Every new user must change the password on first login.
- New endpoint `POST /api/v1/admin/users/{userId}/reset-credentials` (school admin).
- Create responses for staff, students and guardians may include `credentials.initialPassword` (exactly once) when it couldn't be emailed.
- Phone-number login works only when that number belongs to exactly one account in the school.
- Migrations V1 (baseline), V20 (outbox) and V21 (`import_jobs.row_outcomes`) were added.

## Rollback

- **Application:** redeploy the previous jar.
- **Schema:** Flyway has no automatic down-migrations. V20 and V21 only add things, so an older jar still runs against the newer schema; `ddl-auto: validate` ignores extra tables and columns. Take a database backup (or a Neon branch) before every deployment that adds migrations.
