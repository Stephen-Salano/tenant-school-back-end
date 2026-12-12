# Extend Attendance — Access Terminal Connector Design

## Goal

Enable future integration between Psyllabus attendance and external access terminal platforms such as ZKTeco cloud services, while keeping Psyllabus as the canonical source of truth for school attendance rules, tenant isolation, auditability, and stakeholder-facing attendance views.

The design goal is not to replace Psyllabus attendance. The goal is to:

- keep `AttendanceRecord` as the official attendance model for school workflows
- accept terminal access events as an external signal source
- translate terminal events into verified attendance suggestions or controlled attendance writes
- isolate vendor-specific logic behind adapters so the core attendance module stays vendor-agnostic

## Core Principle

Psyllabus should own the final attendance decision.

Access terminals are good at:

- proving that a person badge, biometric identity, or device profile was seen at a gate
- providing timestamps and terminal metadata
- producing raw entry and exit events

Access terminals are not, by themselves, the final attendance authority for a school context because they do not know:

- whether the person is staff, student, guardian, or visitor in Psyllabus terms
- which tenant the event belongs to unless we map it
- which class should be marked for a student
- school-specific attendance rules such as same-day-only, class-based marking, academic term validity, or teacher assignment rules

So the safe model is:

1. ingest external access events
2. normalize and store them
3. map them to Psyllabus identities
4. evaluate school rules
5. either:
   - create a verified attendance action, or
   - create a reviewable attendance suggestion, or
   - reject the event with a traceable reason

## Recommended Architecture

### 1. Connector Layer

Create a vendor adapter layer instead of integrating ZKTeco-specific logic directly into `attendance/`.

Recommended package direction for a later milestone:

```text
integration/
  access/
    controller/
    service/
    dto/
    entities/
    repository/
    vendor/
      zkteco/
      generic/
```

This layer should handle:

- vendor authentication
- webhook verification or scheduled polling
- raw payload capture
- event normalization
- retry and dead-letter handling
- idempotent ingestion

### 2. Canonical Internal Event Model

Do not map vendor payloads straight into `AttendanceRecord`.

Create an internal normalized event such as `AccessTerminalEvent` with fields like:

- `id`
- `tenantId`
- `provider`
- `providerDeviceId`
- `providerEventId`
- `providerPersonId`
- `psyllabusUserId`
- `psyllabusStudentId`
- `psyllabusStaffId`
- `eventType` such as `ENTRY`, `EXIT`, `ACCESS_GRANTED`, `ACCESS_DENIED`
- `occurredAt`
- `deviceTime`
- `receivedAt`
- `terminalName`
- `terminalLocation`
- `rawPayload`
- `processingStatus`
- `processingError`
- `idempotencyKey`

This becomes the immutable audit trail for external terminal activity.

### 3. Identity Mapping Layer

You will need a reliable mapping between the vendor’s person identifier and Psyllabus identities.

Recommended mapping entity:

`AccessIdentityLink`

Fields:

- `tenantId`
- `provider`
- `providerPersonId`
- `providerCardNumber`
- `providerBiometricReference`
- `userId`
- `studentId`
- `staffId`
- `status`
- `lastVerifiedAt`

This is mandatory. Without it, cross-tenant ambiguity and wrong-person attendance writes become very likely.

### 4. Attendance Decision Layer

Add a service that interprets terminal events using school rules.

Recommended future service:

`AttendanceTerminalIntegrationService`

Responsibilities:

- receive normalized access events
- resolve tenant and linked Psyllabus identity
- determine if the event is staff-focused or student-focused
- decide whether the event can create attendance directly
- decide whether the event should create an attendance suggestion only
- log a sanitized audit record for the decision

### 5. Write Policy

Do not allow terminal events to bypass the attendance service contract.

Two safe patterns are possible:

#### Pattern A — Suggestion First

Terminal event produces an `AttendanceSuggestion` and a teacher/admin reviews it before final marking.

Use this when:

- rollout is new
- device identity quality is uncertain
- terminals are only at school gates, not class-specific locations

#### Pattern B — Controlled Auto-Mark

Terminal event can auto-mark attendance only when strict conditions are met.

Example conditions:

- terminal is configured as an approved attendance source for the tenant
- identity link is active and verified
- event is for a student or staff account already mapped in Psyllabus
- event time falls within configured attendance windows
- current academic term exists
- student is actively enrolled
- class resolution is deterministic
- no existing class/day attendance conflict exists

Even in auto-mark mode, the write should still flow through the attendance domain so the same validation, tenant scope, and audit rules apply.

## What Would Be Needed

## Product Decisions

Before building anything, the school product rules must be explicit:

- Do we support staff attendance only first, or students too?
- Is terminal attendance authoritative, or only advisory?
- For students, does one gate entry mark all-day attendance, or only arrival status?
- How do we determine the class for a student if they move during the day?
- What is the late threshold per school or per branch?
- Can one user have multiple active identities across providers?
- What should happen with duplicate swipes, entry/exit pairs, or offline terminal backfills?

## Data Model Additions

Likely future entities:

- `AccessProviderConfig`
- `AccessTerminal`
- `AccessIdentityLink`
- `AccessTerminalEvent`
- `AttendanceSuggestion`
- optionally `AttendanceIntegrationRun` for sync batch traces

Likely future config fields:

- provider base URL
- API key / secret
- webhook secret
- polling cursor
- time zone
- allowed attendance window
- late cutoff
- provider-to-branch mapping
- terminal-to-branch mapping
- auto-mark enabled flag
- staff attendance enabled flag
- student attendance enabled flag

## Infrastructure Needs

Recommended technical requirements:

- encrypted secret storage for provider credentials
- webhook endpoint support or scheduled polling job
- retry-safe event ingestion
- queue-based processing for resilience
- dead-letter handling for malformed or unresolvable events
- metrics and alerting for sync failures
- audit logs for writes and mapping changes

Given the current project architecture, a good fit would be:

- ingestion API or polling job in an `integration/access` feature
- async processing with RabbitMQ
- scheduled reconciliation through `MaintenanceService` or a dedicated integration maintenance path

## Security and Compliance Requirements

This integration touches sensitive identity and biometric-adjacent systems, so the minimum controls should include:

- tenant-scoped provider configs only
- no unscoped repository reads
- encrypted provider secrets
- webhook signature verification if supported
- strict idempotency on provider event IDs
- sanitized audit logs only
- no raw biometric templates stored in Psyllabus
- no raw PII or vendor tokens in INFO logs
- access to connector configuration limited to `ADMIN`

Important K-DPA stance:

- Psyllabus should not become a biometric storage system
- store references, mappings, and event metadata
- avoid persisting biometric template bodies unless there is a clear legal and product decision to do so

## Recommended Rollout Order

### Phase 1 — Staff Access Sync Only

Start with staff, not students.

Reason:

- staff identity mapping is simpler
- staff attendance does not require class resolution
- lower risk of corrupting student attendance records

Deliverables:

- provider config
- terminal registry
- identity mapping
- raw event ingestion
- staff presence dashboard or attendance suggestion view

### Phase 2 — Student Event Suggestions

Use terminal events to suggest student attendance, but require teacher/admin confirmation.

Deliverables:

- student identity linking
- event-to-student resolution
- attendance suggestion records
- teacher/admin review workflow

### Phase 3 — Limited Auto-Mark

Allow auto-mark only for schools that explicitly enable it and only when rule confidence is high.

Deliverables:

- time-window rules
- class resolution rules
- conflict handling
- reconciliation tooling

## Suggested Processing Flow

1. ZKTeco cloud pushes a webhook or Psyllabus polls the vendor API.
2. Psyllabus validates the source and builds an idempotency key from provider event identity.
3. Raw payload is stored in `AccessTerminalEvent`.
4. Identity mapping resolves the vendor person to a tenant-scoped Psyllabus user.
5. Rules engine decides whether the event is:
   - ignored
   - stored for review
   - translated into an attendance suggestion
   - translated into a domain attendance write
6. Final attendance write, if allowed, goes through attendance domain validation.
7. Audit entry is recorded with sanitized metadata.

## Conflict Handling Rules

These rules should exist from day one:

- duplicate provider event IDs must be ignored idempotently
- repeated swipes inside a short dedupe window should not create duplicate attendance decisions
- unresolved identity mappings must not create attendance
- cross-tenant mapping mismatches must be rejected
- terminal events arriving after manual attendance already exists should not overwrite the manual record in foundation mode
- backfilled events from offline devices should be stored, but not silently mutate closed attendance days unless an explicit reconciliation flow is built

## Reconciliation Strategy

You will eventually need a reconciliation screen for admins.

That screen should show:

- terminal events received
- mapping result
- attendance decision taken
- conflicts
- unlinked identities
- duplicate or stale events
- manual overrides

This matters because physical access events and school attendance semantics will drift in real life.

## How This Fits the Current Attendance Model

The current attendance foundation already has the right constraints:

- tenant-scoped attendance
- immutable class/day attendance
- same-day rules
- role-aware reads
- audit logging

For terminal integration, do not weaken those constraints. Instead:

- extend attendance with an external event pipeline
- let the connector produce verified inputs
- keep `AttendanceService` as the protected write boundary

That preserves the current safety guarantees.

## Future Milestone Suggestion

A reasonable future milestone could be:

`SM5.5 — Attendance Terminal Integration`

Possible tasks:

1. Provider config and secret management
2. Access terminal registry and branch mapping
3. Raw event ingestion and normalized event storage
4. Identity linking for staff
5. Staff presence reporting
6. Student event suggestion workflow
7. Controlled auto-mark policy
8. Reconciliation dashboard and audit views

## Mermaid — High-Level Component Flow

```mermaid
flowchart LR
    ZK[ZKTeco Cloud / Vendor API]
    WH[Webhook or Polling Connector]
    NORM[Normalize Vendor Payload]
    EVT[(AccessTerminalEvent)]
    MAP[Identity Mapping]
    RULES[Attendance Decision Layer]
    SUG[(AttendanceSuggestion)]
    ATT[AttendanceService]
    REC[(AttendanceRecord)]
    AUD[(AuditLog)]

    ZK --> WH
    WH --> NORM
    NORM --> EVT
    EVT --> MAP
    MAP --> RULES
    RULES --> SUG
    RULES --> ATT
    ATT --> REC
    ATT --> AUD
    RULES --> AUD
```

## Mermaid — Sequence for Controlled Auto-Mark

```mermaid
sequenceDiagram
    participant Vendor as ZKTeco Cloud
    participant Connector as Access Connector
    participant Store as AccessTerminalEvent Store
    participant Mapper as Identity Mapper
    participant Rules as Attendance Decision Layer
    participant Attendance as AttendanceService
    participant Audit as AuditService

    Vendor->>Connector: Webhook or polled event
    Connector->>Connector: Validate signature / auth
    Connector->>Store: Save normalized event idempotently
    Store-->>Connector: Event stored
    Connector->>Mapper: Resolve providerPersonId to Psyllabus identity
    Mapper-->>Connector: Linked tenant/user/student/staff
    Connector->>Rules: Evaluate attendance policy
    Rules->>Attendance: Attempt controlled attendance write
    Attendance-->>Rules: Success or conflict
    Rules->>Audit: Log sanitized decision
```

## Mermaid — Decision Branches

```mermaid
flowchart TD
    A[Access Event Received] --> B{Valid Provider Event?}
    B -- No --> X[Reject and Audit]
    B -- Yes --> C{Identity Linked?}
    C -- No --> Y[Store as Unlinked Event]
    C -- Yes --> D{Auto-Mark Enabled?}
    D -- No --> E[Create Attendance Suggestion]
    D -- Yes --> F{Rules Pass?}
    F -- No --> G[Store Conflict / Review Required]
    F -- Yes --> H[Call AttendanceService]
    H --> I[Create AttendanceRecord]
```

## Recommendation

If this becomes a real milestone later, build it as an integration feature with:

- raw event persistence first
- staff-only rollout first
- suggestion-first policy before auto-mark
- strict identity linking before any attendance write

That path is safer, easier to debug, and consistent with the current Psyllabus security and attendance foundations.
