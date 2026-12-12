# Architecture

Psyllabus Platform API is a **modular monolith**: one Spring Boot 3.5 application (Java 21) that serves many Kenyan schools from one shared PostgreSQL database. Each school is a *tenant*. This document explains how a request is handled and where the moving parts are. For setup, see [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md).

- [System context](#system-context)
- [Code layout](#code-layout)
- [Request pipeline](#request-pipeline)
- [Multi-tenancy](#multi-tenancy)
- [Authentication and authorization](#authentication-and-authorization)
- [Asynchronous work (RabbitMQ)](#asynchronous-work-rabbitmq)
- [Email delivery](#email-delivery)
- [Bulk onboarding (CSV import)](#bulk-onboarding-csv-import)
- [Caching](#caching)
- [Auditing and data protection](#auditing-and-data-protection)
- [Observability](#observability)
- [Known gaps](#known-gaps)

![System context](architecture/system_architecture_context.png)

More diagrams: [subdomain-driven multi-tenant architecture](architecture/Subdomain%20driven%20multi-tenant%20architecture.drawio.svg), and the auth flow in `docs/architecture/subdomain multi-tenant auth architecture.drawio` (open it in draw.io).

---

## System context

```mermaid
flowchart LR
    FE[Frontend SPA<br/>school subdomains] -->|HTTPS + JWT| API
    PA[Platform admin tools] -->|X-Platform-Key + JWT| API
    subgraph API[Psyllabus Platform API]
      direction TB
      WEB[REST controllers] --> SVC[Services]
      SVC --> OUTBOX[(outbox_messages)]
      RELAY[OutboxRelay] --> MQ
      LST[RabbitMQ listeners] --> SVC
    end
    SVC --> PG[(PostgreSQL 16)]
    SVC --> RD[(Redis 7<br/>cache)]
    SVC --> MQ[[RabbitMQ]]
    MQ --> LST
    LST -->|SMTP| MAIL[Resend / Mailtrap]
    LST -.->|SMS, scaffolding| AT[Africa's Talking]
    API -->|metrics| PROM[Prometheus] --> GRAF[Grafana]
    API -->|logs/*.log| ALLOY[Alloy] --> LOKI[Loki] --> GRAF
```

| Dependency | Used for | Required to start |
|------------|----------|:-----------------:|
| PostgreSQL 16 | All persistent data. Flyway migrations. | yes |
| Redis 7 | Spring Cache: claims, tenant lookups, school profiles, subscriptions, channel config | yes |
| RabbitMQ 3 | Email and SMS notifications, CSV imports, audit exports, assignment events | yes |
| SMTP provider | Resend in prod, a Mailtrap sandbox in dev | config only (it isn't contacted at startup) |
| Prometheus, Grafana, Loki, Alloy | Metrics and logs | no |
| Sentry | Error tracking (only when `SENTRY_DSN` is set) | no |
| Cloudinary | File storage (only when configured) | no |

## Code layout

The code is organized by feature under `src/main/java/io/psyllabus/platform/`. Each feature package uses the same sub-packages: `controller/`, `service/` (interface plus `impl/`), `repository/`, `entities/`, `dto/request|response/`, `enums/`, and `mapper/` (MapStruct).

| Package | Status | Responsibility |
|---------|--------|----------------|
| `common` | ✅ | Filters, security config, RabbitMQ/Redis/email config, exceptions + `GlobalExceptionHandler`, `ApiResponse`/`PageResponse`, `TenantContext`, the dev seeder, `MaintenanceService`, `/api/health` |
| `auth` | ✅ | Tenant user login, JWT, refresh tokens, claims, forced password change, temporary credentials, admin credential reset |
| `platformadmin` | ✅ | Platform-admin login (separate `platform_admins` table), cross-tenant school provisioning, KPIs, import monitoring |
| `school` | ✅ | Schools (tenants), onboarding, school profile with JSONB settings tabs, lifecycle (`ACTIVE`/`SUSPENDED`/`DEACTIVATED`) |
| `tenant` | ✅ | Per-tenant secrets (Resend key, Africa's Talking, M-Pesa) and channel config (email/SMS on/off, sender name) |
| `branch` | ✅ | Campuses within a school. A `MAIN` branch is created on provisioning. |
| `academic` | ✅ | Academic years and terms, classes and enrollments, subjects, subject groups and categories, teacher assignments |
| `staff`, `student`, `guardian` | ✅ | People records linked to `users`. Student–guardian links. |
| `onboarding` | ✅ | CSV templates, two-phase validation, async import jobs, completion and error reports |
| `assignment` | ✅ | Teacher assignments (`DRAFT → ACTIVE → CLOSED → ARCHIVED`), student submissions, grading |
| `grading` | ✅ | Grading schemes and levels (CBC, IGCSE), grade resolution |
| `attendance` | ✅ | Daily attendance: immutable, idempotent, role-scoped reads |
| `audit` | ✅ | `audit_logs`, query API, async CSV export |
| `messaging` | ✅ partial | Email pipeline (outbox, listener, SMTP) and notice board (`/api/messages`). SMS listener and templates are scaffolding. |
| `subscription` | ✅ | Plans (Basic, Professional, Enterprise), `@RequireFeature` gating through `SubscriptionInterceptor` |
| `ai`, `analytics`, `assessment`, `payments` | ⬜ stubs | Empty classes that hold the package shape for planned work. No behaviour yet. |

`MILESTONES.md` shows what is done and what is planned.

## Request pipeline

```mermaid
sequenceDiagram
    participant C as Client
    participant R as RequestIdFilter
    participant T as TenantFilter
    participant K as PlatformKeyFilter
    participant P as PlatformAdminAuthFilter
    participant J as JwtAuthFilter
    participant S as SuspensionFilter
    participant I as SubscriptionInterceptor
    participant H as Controller → Service
    C->>R: request
    R->>T: X-Trace-ID trace id into MDC + response header
    T->>K: TenantContext = school id (Host subdomain / custom domain / X-Tenant-ID in dev)
    K->>P: /api/platform/** must carry X-Platform-Key
    P->>J: platform-admin JWT on /api/platform/**
    J->>S: tenant-user JWT → SecurityContext (must match the tenant)
    S->>I: rejects SUSPENDED / DEACTIVATED schools
    I->>H: @RequireFeature checked against the plan
    H-->>C: ApiResponse envelope (success, message, data, timestamp)
```

- Every response has the same envelope, `ApiResponse`. Errors are mapped centrally in `common/exception/GlobalExceptionHandler`.
- `@PreAuthorize("hasRole('ADMIN')")` and similar annotations on controllers enforce roles. `common/security/ScopeGuard` narrows staff access to their branch or school (`AccessScope`: `BRANCH`, `SCHOOL`, `SYSTEM`, `PLATFORM`).
- Public endpoints are listed in `SecurityConfig`: login, refresh, logout, reset-required, forgot-password, platform auth, and `/api/health`. Dev and test also open Swagger and actuator.

## Multi-tenancy

- **Shared schema, discriminator column.** Every tenant-owned table has `tenant_id` (the school's id), and every repository query filters on it (`findByIdAndTenantId…`). Postgres has no row-level security, so **forgetting the filter leaks data across schools**. Code review must check for it.
- **Resolution** (`TenantFilter`, which runs before authentication):
  1. In `dev`/`test` only, an `X-Tenant-ID` header holding the slug (`stmary`) or a UUID wins.
  2. Otherwise the `Host` header is used. `stmary.<base-domain>` resolves through the subdomain; anything else is looked up as the school's custom domain.
  3. Lookups are cached in Redis (`tenant-subdomain`, `tenant-custom-domain`, `tenant-id`). An unknown tenant returns `404`.
- **`TenantContext`** is a ThreadLocal, set per request and cleared in `finally`. Work outside a request (RabbitMQ listeners, schedulers, the seeder) must set it explicitly through `TenantExecutionService`.
- **Tokens are tenant-bound.** `JwtAuthFilter` loads the token's user with `findByUsernameAndTenantId` for the tenant the request resolved to. A token from another school finds no user and is rejected.
- **Platform admins** are not tenant users. They live in `platform_admins`, authenticate at `/api/platform/auth/login`, and act across tenants through `/api/platform/**`.

## Authentication and authorization

| User type | Who | Login |
|-----------|-----|-------|
| `PLATFORM_ADMIN` | Psyllabus operators | `POST /api/platform/auth/login` + `X-Platform-Key` |
| `ADMIN` | School administrators | `POST /api/auth/login` + tenant |
| `STAFF` | Teachers and other staff (login: employee number) | 〃 |
| `STUDENT` | Students (login: admission number) | 〃 |
| `PARENT` | Guardians (login: email, or phone when it's unique in the school) | 〃 |

- **Tokens.** Short-lived **access JWT** (HS256, signed with `jwt.signing-key`), sent as `Authorization: Bearer`. The **refresh token** is in an HttpOnly cookie (`refresh_token`; platform admins use `platform_refresh_token`). It's stored hashed in the database and rotated on every refresh. Expired tokens are purged nightly.
- **Claims.** `GET /api/auth/claims` returns the user's role-specific context (staff, student or guardian details) and is cached in Redis (`userClaims`). Mutations that change claims evict that cache.
- **First login.** Every new account has `mustChangePassword = true`. Login then answers `passwordChangeRequired: true` with a change token, and the client completes `POST /api/auth/reset-required`. Passwords must pass `PasswordServiceImpl` (upper, lower, digit and symbol; at most 72 bytes, the BCrypt limit).
- **Initial credentials.** When a school admin, branch admin, staff member, student or guardian is created, `TemporaryPasswordGenerator` makes a 16-character random password. `AccountCredentialService` then either:
  - **emails it** (`ACCOUNT_WELCOME` template) when the person has a real email address and the school can send email, or
  - **returns it once** in the create response (`credentials.delivery = MANUAL`, `credentials.initialPassword`), so the admin can hand it over.

  `POST /api/v1/admin/users/{userId}/reset-credentials` issues a fresh one. Passwords are never stored in plain text: not in import reports, logs or the outbox (outbox rows are deleted once relayed).

## Asynchronous work (RabbitMQ)

All topology is declared in `common/config/RabbitMQConfig` and named in `RabbitMQConstants`.

| Exchange (topic) | Queue | Routing key | Consumer |
|------------------|-------|-------------|----------|
| `psyllabus.notifications` | `psyllabus.notifications.email` | `notification.email.#` | `EmailNotificationListener` |
| 〃 | `psyllabus.notifications.sms` | `notification.sms.#` | `SmsNotificationListener` |
| `psyllabus.onboarding` | `psyllabus.onboarding.student-import` | `onboarding.student` | `StudentImportListener` |
| 〃 | `psyllabus.onboarding.staff-import` | `onboarding.staff` | `StaffImportListener` |
| `psyllabus.audit-export` | `psyllabus.audit-export.jobs` | `audit.export.job` | `AuditExportListener` |
| `psyllabus.assignments` | `psyllabus.assignments.published`, `.submission.received`, `.submission.graded` | `assignment.*` | `AssignmentPublishedListener`, … |

- **Failure handling.** Listener retries: 3 attempts with exponential backoff from 2 s, capped at 30 s. After that the message is rejected without requeue and lands in the queue's **`.dlq`** through the exchange's `.dlx`. Messages that can never succeed, such as an email template that fails to render, skip the retries and go straight to the DLQ.
- **Idempotency.** `processed_messages` records handled message ids, so a redelivery is ignored.
- Listeners run on **virtual threads** (`spring.threads.virtual.enabled`).

## Email delivery

```mermaid
flowchart LR
    A[Service, in its DB transaction] -->|OutboxService.enqueueEmail| O[(outbox_messages)]
    O -->|OutboxRelay every 2 s<br/>FOR UPDATE SKIP LOCKED| X[[psyllabus.notifications]]
    X --> Q[[...email queue]]
    Q --> L[EmailNotificationListener]
    L --> R{MailSenderResolver}
    R -->|WELCOME_ADMIN, WELCOME_ADMIN_CONFIRMATION| P[Platform SMTP account<br/>RESEND_API_KEY or Mailtrap]
    R -->|everything else| T{school email enabled<br/>and school's own Resend key?}
    T -->|yes| TS[smtp.resend.com with the school's key<br/>school's from-name / reply-to]
    T -->|no| SKIP[skipped, logged]
```

1. **Transactional outbox.** Code never publishes to RabbitMQ directly. `OutboxService.enqueueEmail` (`Propagation.MANDATORY`) writes a row in the caller's transaction, so a rolled-back operation (for example one failed CSV row) sends nothing. A broker outage delays emails but doesn't fail the operation.
2. **Relay.** `OutboxRelay` locks a batch of due rows, publishes them and deletes them. If publishing fails, it retries with exponential backoff (2^n seconds, capped at 15 minutes).
3. **Listener.** It sends **synchronously** and records the message as processed only after SMTP accepts it. A failure throws, which leads to retries and then the DLQ. Nothing is acknowledged before the email is actually sent.
4. **Routing.** Platform emails always use the platform account. Tenant emails use the school's own Resend API key (tenant secret `RESEND_API_KEY`) and respect the school's channel config. Without a key they're skipped, and credentials fall back to manual handover.
5. Templates are Thymeleaf, in `src/main/resources/templates/emails/`. `EmailTemplateType` maps each type to its template file and subject.

## Bulk onboarding (CSV import)

1. `GET /api/onboarding/templates/...` downloads a CSV template.
2. Upload, then **Phase 1** format validation with no database calls (columns, formats, at most 500 rows / 5 MB), then **Phase 2** reference validation (classes, subjects, duplicates).
3. An `import_jobs` row is queued on RabbitMQ.
4. The listener processes **batches of 50**, each row in its own `REQUIRES_NEW` transaction, so bad rows become row errors instead of failing the job. Progress is checkpointed in `processedRows`, so a restarted job resumes where it stopped.
5. Guardians are de-duplicated by email or phone within the tenant. Accounts get temporary credentials as described above.
6. When the job finishes, the admin gets a summary email. `GET /api/onboarding/jobs/{id}/completion-report` returns the identifiers and errors per row (no passwords). Raw CSV data is cleared after 24 h.

## Caching

Spring Cache on Redis, with a 1 h default TTL and no null values: `userClaims`, `userProfile`, `tenant-id`, `tenant-subdomain`, `tenant-custom-domain`, `schoolProfiles`, `subscriptions`, `channelConfig`. Any write that changes cached data must `@CacheEvict` the matching entry.

## Auditing and data protection

The platform handles minors' personal data and follows the Kenya Data Protection Act (K-DPA).

- `AuditService.log(action, entityType, entityId, details)` writes `audit_logs` in the caller's transaction. Use it on writes and on sensitive reads.
- Platform admins see every audit entry, school admins only their tenant's (`/api/platform/audit`, plus an async CSV export).
- Never log PII: names, phone numbers, emails, passwords, raw CSV rows. Log ids and counts instead.
- Most entities extend `Auditable` (Spring Data auditing: `createdAt`, `updatedAt`, `createdBy`, …).

## Observability

| Signal | Path |
|--------|------|
| Logs | `logback-spring.xml`: readable console in dev, JSON (Logstash encoder) in staging/prod, plus `logs/psyllabus.log` (rolled daily) in every profile. Alloy tails `logs/` and ships it to Loki. Every line carries `traceId` (from or added to the `X-Trace-ID` header), `tenantId` and `userId` through MDC. |
| Metrics | Micrometer → `/actuator/prometheus` on the management port (9091; prod 127.0.0.1:9090). Prometheus scrapes it every 15 s. |
| Health | `/api/health` (custom: Postgres, Redis, RabbitMQ plus the observability services; `503` if any is down) and `/actuator/health`. |
| Errors | Sentry, when a DSN is configured. |

## Known gaps

These are worth knowing before you change the areas involved:

- `ai`, `analytics`, `assessment` and `payments` are empty stubs. Exams and the grade book (SM5.12–5.17) haven't been started.
- The guardian self-verification flow (`/api/auth/guardian/verify`) from the original SM5.18 plan wasn't built. Guardians get temporary credentials like everyone else.
- SMS (Africa's Talking) has a listener and templates, but nothing sends through it end to end yet.
- Rate limiting (Bucket4j is a dependency) isn't wired up.
- `HealthService` checks Postgres through `spring.datasource.host/port`, which aren't standard Spring properties. It defaults to `localhost:5432`, so with a remote database the health endpoint reports Postgres DOWN even when the app is fine.
- `CorsConfig` still has placeholder wildcard domains (`*.psyllabus.io`). Confirm them before production.
