# Database

The database is PostgreSQL 16. Every school (tenant) shares the same tables, and each row carries a `tenant_id` (see [ARCHITECTURE.md → Multi-tenancy](ARCHITECTURE.md#multi-tenancy)). Flyway owns the schema. Hibernate only checks it, except in dev.

## How each environment gets its schema

| Profile | `ddl-auto` | Flyway | What happens |
|---------|-----------|--------|--------------|
| `dev` | `create-drop` | off | Hibernate creates the tables from the entities on startup, drops them on shutdown, and `DevDataSeeder` re-seeds them. Fast, but migrations never run. |
| tests (`./mvnw test`) | `validate` | on | `PsyllabusPlatformApiApplicationTests` starts an empty Testcontainers Postgres 16, runs **every** migration, and lets Hibernate validate the result. `FlywayUpgradeFromV13Tests` checks the upgrade path from V13. Both tests are skipped when Docker isn't available. |
| `staging`, `prod` | `validate` | on | Pending migrations run on startup. If the schema then disagrees with the entities, the app refuses to start. |

## Migrations

They live in `src/main/resources/db/migration/`:

| Version | What it does |
|---------|--------------|
| `V1__baseline_schema.sql` | Every table that existed before Flyway was adopted: schools, users, branches, academic structure, staff, students, guardians, subscriptions, audit logs, refresh tokens, … Generated from the Hibernate model. |
| V2–V6 | Don't exist. Flyway allows the gap. |
| `V7` | `import_jobs` (CSV onboarding) |
| `V8` | `messages` (notice board) |
| `V9` | `processed_messages` (RabbitMQ idempotency) |
| `V11` | `student_class_enrollments` |
| `V12` | grading schemes and levels, assignments, submissions, attachments |
| `V13` | `attendance_records` |
| `V14` | backfills null `branches.status` |
| `V15` | `audit_export_jobs` |
| `V16` | widens `import_batch_outcomes` columns |
| `V17` | `version` (optimistic locking) on `schools` and `school_profiles` |
| `V18` / `V19` | `tenant_secrets` / `tenant_channel_configs` |
| `V20` | `outbox_messages` (transactional outbox for emails) |
| `V21` | `import_jobs.row_outcomes` |

### Adding a migration

1. Change the entity.
2. Add `V22__short_description.sql` (the next free number, two underscores). Write plain PostgreSQL, and use `IF NOT EXISTS` where that's cheap.
3. Run `./mvnw test`. A missing or wrong migration makes the context test fail with a Hibernate *schema-validation* error naming the table or column.
4. **Never edit a migration that has already been deployed.** Flyway checksums every applied file and refuses to start when one changes. Fix mistakes with a new migration.

Watch out for column names that differ from the field name. For example, `Student.admissionDate` is mapped to the column `addmission_date`, typo included. Copy the name from `@Column(name = …)`, not from the field.

### Running Flyway locally

To keep data between restarts, or to run the real migrations instead of Hibernate's generated schema, start the dev profile with:

```bash
SPRING_FLYWAY_ENABLED=true SPRING_JPA_HIBERNATE_DDL_AUTO=validate ./mvnw spring-boot:run
```

On an empty database Flyway runs V1 → V21, and the seeder fills it the first time. Later starts keep the data: the seeder skips schools that already exist.

To get back to a clean slate:

```bash
docker compose down -v     # deletes the postgres_data volume (and Grafana/Prometheus data)
docker compose up -d
```

## Pointing Flyway at an existing database

A database that Hibernate built (or that predates V1) has tables but no `flyway_schema_history`. Flyway refuses to touch a non-empty schema without that history table. Baseline it once:

1. Work out which migration the schema already matches. Usually that's the version the app was on when the database was last updated. Compare with `pg_dump --schema-only` against a fresh database migrated to that version.
2. Start once with:
   ```bash
   SPRING_FLYWAY_BASELINE_ON_MIGRATE=true
   SPRING_FLYWAY_BASELINE_VERSION=<that version>     # e.g. 13
   ```
   Flyway records the baseline, then runs only the later migrations.
3. Remove the two variables afterwards. Baselining applies only once, to a schema with no history.

`application-dev.yml` already contains `baseline-version: 13`. It takes effect only if you switch Flyway on in dev.

## Housekeeping jobs

`MaintenanceService` runs these on schedules (server time):

| When | What |
|------|------|
| 02:00 daily | Clears `import_jobs.raw_data` (uploaded CSV content) 24 h after a job finishes. |
| 03:00 daily | Deletes attendance records for terms that ended more than 14 days ago. |
| 23:00 daily | `RefreshTokenServiceImpl` purges expired refresh tokens. |
| every 2 s | `OutboxRelay` publishes pending `outbox_messages` to RabbitMQ and deletes the rows it sent. |

## Connecting

```bash
docker exec -it psyllabus-postgres psql -U postgres -d psyllabus_dev
\dt            -- tables
\d+ users      -- one table
```
