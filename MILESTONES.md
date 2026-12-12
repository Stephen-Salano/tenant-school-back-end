# SchoolMgmt — SubMilestone Arc (SM0 → SM7)

**Status:** In progress. SM0–SM4 are complete. In SM5, everything up to SM5.10 is done, plus SM5.18; SM5.9 Tier 3 and SM5.11 aren't done, and SM5.12–SM5.17 haven't started. SM6 and SM7 are partially done.
**Current Focus:** Hand-off. Next up: SM5.12 (Exam Schedule Foundation). See [Next up](#next-up-hand-off-notes).
**Last Updated:** 2026-12-12
**Team:** 3 people (2 devs, 1 business)

---

## Progress Overview

- [x] **SM0 — HOTFIX: Secure `/onboard`** (Completed)
- [x] **SM1 — Platform Admin Layer** (Completed)
- [x] **SM2 — Rich School Profile** (Completed)
- [x] **SM3 — Academic Structure** (Completed)
- [x] **SM4 — Bulk Onboarding: Staff, Students, Guardians** (Completed)
- [/] **SM5 — Assignments & Grading** (SM5.1–5.10 and SM5.18 done; SM5.9 Tier 3 and SM5.11 not done; SM5.12–5.17 not started)
- [/] **SM6 — Messaging & Unified Communications** (Partial: email pipeline, per-school keys and notice board done; SMS and direct messaging pending)
- [/] **SM7 — Infrastructure** (Partial: structured logging, trace ids and observability stack done; rate limiting pending)

### Last Delivered — Onboarding Email & First-Time Login Flow (PR #96, 2026-12-12)

- [x] **SM5.18 — Onboarding Email & First-Time Login Flow**. Built with design changes; see the SM5.18 section.

---

## SM0 — HOTFIX: Secure `/onboard` (Issue #35) ✅
- [x] `PlatformKeyFilter.java`: Guards `/api/schools/onboard` and `/api/platform/**`.
- [x] Config: `platform.api-key` added to `application.yml`.
- [x] `SecurityConfig.java`: Registered `PlatformKeyFilter`.

## SM1 — Platform Admin Layer ✅
- [x] Extend Enums: `UserType.PLATFORM_ADMIN`, `AccessScope.PLATFORM`.
- [x] `TenantFilter.java`: Modified to bypass for `PLATFORM_ADMIN`.
- [x] `PlatformAdminController.java`: Cross-tenant school management.
- [x] `PlatformAdminService.java`: Implementation for cross-tenant ops.
- [x] `DataSeeder.java`: Dev seeding for schools and admin.
- [x] Dev Subscription Bypass: `SubscriptionInterceptor` updated.
- [x] `mustChangePassword` flag + Force Reset Flow.

## SM2 — Rich School Profile (Settings Tabs) ✅
- [x] `SchoolProfile.java` entity: JSONB fields for settings.
- [x] `CurriculumType.java` enum: CBC/IGCSE support.
- [x] Request/Response DTOs: Nested records for settings tabs.
- [x] `SchoolService`: `updateSchoolProfile` and `getSchoolProfile`.
- [x] `SchoolController`: `/api/schools/me/profile` endpoints.

## SM3 — Academic Structure ✅
- [x] `SubjectGroup` (replacing Department): Implementation complete.
- [x] `AcademicYear` & `AcademicTerm`: Year/Term management.
- [x] `SchoolClass`: Stream-validated class creation.
- [x] `Subject` & `SubjectCategory`: Curriculum-driven subjects.
- [x] `TeacherAssignment`: Link between teacher, class, and subject.

## SM4 — Bulk Onboarding: Staff, Students, Guardians ✅
- [x] **4.0 Pre-flight:** Dependencies added (`commons-csv`, `africastalking`, `resend`). `RabbitMQConfig` retry logic and virtual threads configured.
- [x] **4.1 IdentifierService (Luhn):** Implementation complete.
- [x] **4.2 ImportJob Entity & Repository:** Implementation complete.
- [x] **4.3 RabbitMQ Config Extension:** Topology for onboarding created.
- [x] **4.6 CSV Templates & TemplateController:** Complete. Standardized static template serving with auditing.
- [x] **4.7 CsvValidationService (Two-Phase):** Complete. Format (Phase 1) and Reference (Phase 2) validation implemented.
- [x] **4.8 Onboarding Service & Controller:** Complete. Full lifecycle management including re-queueing and error reports.
- [x] **Pre-flight QA Fixes:** Harden shared DTO/exception behavior and remove drift before listeners land.
    - [x] Normalize `PageResponse` serialization toward frontend expectations without breaking existing wrappers.
    - [x] Fix `DataIntegrityViolationException`, malformed JSON, constraint violation, and missing-route handlers to return correct `ApiResponse` payloads.
    - [x] Consolidate stale-import cleanup into `common/config/MaintenanceService` as the only scheduled raw-data cleanup path.
    - [x] Remove duplicate scheduled cleanup from onboarding package to prevent double execution at 02:00 AM.
    - [x] Fix `PlatformAdminAuthFilter.shouldNotFilter()` path matching for `/api/platform/**`.
    - [x] Replace KPI dashboard import-job counting with repository `countByStatus(...)` queries to avoid hydrating JSONB-heavy `ImportJob` rows.
    - [x] Normalize onboarding invalid-state errors (`completion-report`, `requeue`, `delete`) to handled `ValidationException` responses instead of surfacing HTTP 500.
    - [x] Remove PII-bearing raw database detail from `DataIntegrityViolationException` warn logging.
    - [x] Confirm the 24-hour `rawData` retention design remains active through `MaintenanceService`; do not reintroduce inline nullification on terminal job state.
    - [x] Complete the remaining `ApiResponse` / shared DTO alignment pass and any residual `subject_group_id` cleanup.
- [x] **4.9 Staff Import Listener:** Async consumption of staff jobs with explicit tenant context and resumable batch persistence.
    - [x] Introduce listener execution context that sets and clears `TenantContext` safely outside HTTP request scope.
    - [x] Process queued staff import jobs in batches of 50 with `REQUIRES_NEW` transaction boundaries for partial success.
    - [x] Reuse existing staff/auth domain services for account creation instead of duplicating create logic inside the listener.
    - [x] Apply `assignSubjectGroup(...)` and explicit teacher-assignment creation only after each staff row is successfully created.
    - [x] Resume from `processedRows` after retries or consumer restart rather than replaying the whole job.
    - [x] Emit audit entries for job start, per-batch progress, completion, and fatal failure.
    - [x] Replace the implicit subject-group fallback with explicit CSV-driven teaching assignments and class-teacher assignment mapping.
- [x] **4.10 Student + Guardian Import Listener:** Batch-safe student, guardian, and relationship ingestion.
    - [x] Reuse existing student creation, class assignment, and guardian-linking service flows.
    - [x] Add guardian deduplication by tenant-scoped email/phone before creating a new guardian record.
    - [x] Create `StudentGuardian` links after both student and guardian records exist and belong to the current tenant.
    - [x] Preserve row-level failure isolation: invalid rows become row errors, not whole-job rollbacks.
    - [x] Maintain batch checkpointing through `processedRows` and append-only error tracking.
- [x] **4.11 Completion Report + Admin Notification:** Close the onboarding feedback loop.
    - [x] Add a full completion report download endpoint for admins: `GET /api/onboarding/jobs/{jobId}/completion-report`.
    - [x] Keep error-only CSV download separate from the full completion report.
    - [x] Store enough per-row outcome data to report final identifiers and failure reasons.
    - [x] Stop clearing `rawData` at entity-completion time; let the scheduled cleanup own the 24-hour retention window.
    - [x] Return handled validation errors when the completion report is requested before job completion.
    - [x] Publish an admin-only summary email via RabbitMQ + Resend flow when a job ends.
    - [x] Continue muted-onboarding policy: no activation SMS or email to imported end users.
- [x] **4.12 ClaimsServiceImpl Enhancement:** Enrich the post-login bootstrap payload through `GET /api/auth/claims`.
    - [x] Extend `ClaimsResponse` additively with role-specific domain context (staff, student, guardian).
    - [x] Use tenant-scoped repository lookups to avoid claim-assembly drift.
    - [x] Preserve Redis claim caching and add eviction to any new mutation paths.
- [x] **4.13 Platform Admin Operations:** Finish oversight layer.
    - [x] Introduce `SchoolStatus` enum (`ACTIVE`, `SUSPENDED`, `DEACTIVATED`).
    - [x] Add KPI dashboard aggregation and import-job monitoring endpoints.
    - [x] Implement `SuspensionFilter` to enforce school-level blocking for `SUSPENDED` and `DEACTIVATED` tenants.

### SM4.14 — Tenant Secrets & Channel Config ✅
*Per-tenant provider credential storage (Resend API keys, Africa's Talking creds, M-Pesa keys) and channel toggle flags. Platform admin seeds keys during provisioning; school admin manages own keys. Spec reference: onboarding_comms.MD §3–§10, §14.*

**Dependency:** Must be completed before SM5.18 (onboarding email flow).

- [x] **4.14.1 — TenantSecret entity + repository**: `TenantSecret` entity extending `Auditable` with UUID PK, `tenantId`, `secretType`, `secretValue`, `description`, `isActive`. Unique `(tenant_id, secret_type)`. Repository with `findByTenantIdAndSecretType`, `findAllByTenantId`, `existsByTenantIdAndSecretType`.
- [x] **4.14.2 — SecretType enum**: `RESEND_API_KEY`, `AT_API_KEY`, `AT_USERNAME`, `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`.
- [x] **4.14.3 — TenantChannelConfig entity + repository**: PK = `tenantId` (UUID), one row per school, created on provisioning. Fields: `emailEnabled` (default true), `smsEnabled` (default false), `emailFromName`, `emailReplyTo`. Extends `Auditable`.
- [x] **4.14.4 — TenantSecretService + impl**: `create(upsert)`, `update`, `delete`, `listAll(masked)`, `getRawValue(internal)`. Audit with `AuditAction.TENANT_SECRET`.
- [x] **4.14.5 — TenantChannelConfigService + impl**: `getConfig(@Cacheable)`, `updateConfig(@CacheEvict)`, `isEmailEnabled`, `isSmsEnabled`. Auto-creates default row if missing.
- [x] **4.14.6 — DTOs**: `CreateSecretRequest`, `UpdateSecretRequest`, `ChannelConfigUpdateRequest` (patch semantics), `SecretResponse` (masked), `ChannelConfigResponse` (with `hasResendKey`/`hasAtKey`).
- [x] **4.14.7 — TenantResendFactory**: `@Service` with per-tenant `ConcurrentHashMap<UUID, Resend>` cache. `getClient(tenantId): Optional<Resend>`, `getPlatformClient(): Resend`, `evict(tenantId)`.
- [x] **4.14.8 — EmailNotificationListener update**: Platform templates (`WELCOME_ADMIN`, `WELCOME_ADMIN_CONFIRMATION`) → `getPlatformClient()`. All others → check `isEmailEnabled` → resolve tenant client via `TenantResendFactory` → silent skip if missing.
- [x] **4.14.9 — Platform admin controllers**: `PlatformSecretController` (CRUD `/api/platform/schools/{schoolId}/secrets`) and `PlatformChannelConfigController` (GET/PATCH `/channel-config`). `@PreAuthorize("hasRole('PLATFORM_ADMIN')")`.
- [x] **4.14.10 — School admin controllers**: `SchoolSecretController` (CRUD `/api/schools/me/secrets`) and `SchoolChannelConfigController` (GET/PATCH `/channel-config`). `@PreAuthorize("hasRole('ADMIN')")`, scoped to own tenant.
- [x] **4.14.11 — Auto-create on provisioning**: `SchoolServiceImpl.onboardSchool()` calls `tenantChannelConfigService.createDefault(tenantId)` after main branch creation (Station 3.5).
- [x] **4.14.12 — Migration SQL + compilation**: `V18__create_tenant_secrets.sql`, `V19__create_tenant_channel_configs.sql`. `./mvnw compile -q` passes cleanly.

- [x] **4.14.13 — Post-testing O(n)→O(1) optimization**: `getSecret()` endpoints in both `PlatformSecretController` and `SchoolSecretController` currently call `listAll()` and filter in-memory (O(n)). Fix: add `findById(tenantId, secretId)` to `TenantSecretService` + impl for direct DB lookup, and wire controllers to use it. Same applies to any N+1 queries discovered during testing.

## SM5 — Assignments & Grading ✅

### SM5.1 — Missing Controllers & Health Infrastructure (2026-05-12) ✅
*Added missing REST controllers and services that were stubs, plus infrastructure monitoring.*

**Phase 1.1 — Health Endpoint (`/api/health`)**
- [x] `common/controller/HealthController.java` — new; `GET /api/health`
- [x] `common/service/HealthService.java` — new; TCP checks (Postgres, Redis, RabbitMQ) + HTTP checks (Prometheus, Grafana, Loki, Alloy)
- [x] `common/dto/HealthResponse.java` — new; `status`, `version`, `uptime`, `services[]` with per-service status
- [x] Returns `503` if any service is DOWN
- [x] No auth required; public endpoint

**Phase 1.2 — Subscription Controller**
- [x] `subscription/controller/SubscriptionController.java` — wired to existing `SubscriptionServiceImpl`
- [x] `GET /api/subscriptions/current` (ADMIN)
- [x] `POST /api/subscriptions` (PLATFORM_ADMIN)
- [x] `DELETE /api/subscriptions/current` (ADMIN)

**Phase 1.3 — Audit Controller & Query Service**
- [x] `audit/controller/AuditController.java` — new
- [x] `audit/service/AuditQueryService.java` — new; `JpaSpecificationExecutor` for dynamic filtering
- [x] `audit/repository/AuditLogRepository.java` — extended with query methods + `JpaSpecificationExecutor`
- [x] `GET /api/platform/audit` — paginated, filterable by userId, action, resourceType, date range
- [x] `GET /api/platform/audit/user/{id}` — all actions by a specific user
- [x] `GET /api/platform/audit/export` — CSV export of audit logs
- [x] Scope-gated: PLATFORM_ADMIN sees all; ADMIN sees tenant-scoped logs only

**Phase 1.5 — Grading Level Controller**
- [x] `grading/controller/GradingLevelController.java` — new (was empty stub)
- [x] `grading/service/GradingLevelService.java` — new (was empty stub)
- [x] `grading/service/GradingLevelServiceImpl.java` — new (was empty stub); `@Transactional` at class, `@Transactional(readOnly=true)` on reads
- [x] `grading/dto/request/GradingLevelUpdateRequest.java` — new
- [x] Full CRUD for grading levels within a scheme: `POST`, `GET` (list), `GET /{id}`, `PATCH /{id}`
- [x] Sorted by `sortOrder`
- [x] Tenant-scoped

**Phase 1.6 — Compilation Verification**
- [x] `./mvnw compile -q` passes cleanly — all Phase 1 files compile without errors

---

### SM5.2 — Enhanced Dev Seeder (2026-05-12) ✅
*Replaced the old single-school seeder with a comprehensive two-school dev seed.*

- [x] `common/seed/DevDataSeeder.java` — completely rewritten
- [x] **School A — St. Mary's Academy (`stmary`):**
    - Plan: PROFESSIONAL; Academic years: 2025 (archived) + 2026 (current)
    - 6 classes: Grade 1–3 × East/West
    - 10 subjects across 3 subject groups
    - 2 subject categories: Core, Elective
    - 8 teachers (EMP-0001 to EMP-0008); all assigned to Grade 1 East, Term 1 2026
    - 12 students (ADM-00001 to ADM-00012); 6 in Grade 1 East, 6 in Grade 1 West
    - 8 guardians; linked to students 1–8
    - Skip-if-exists guard on `stmary` subdomain
- [x] **School B — Riverside Academy (`riverside`):**
    - Plan: BASIC; Academic year: 2026 only (current)
    - 4 classes: Grade 1–2 × East/West
    - 8 subjects across 2 subject groups
    - 2 subject categories: Core, Elective
    - 6 teachers (EMP-R001 to EMP-R006); all assigned to Grade 1 East, Term 1 2026
    - 10 students (ADM-R0001 to ADM-R0010); 5 in Grade 1 East, 5 in Grade 1 West
    - 6 guardians; linked to students 1–6
    - Skip-if-exists guard on `riverside` subdomain
- [x] Platform admin seeded: `platform@psyllabus.io` / `PlatformAdmin@123`
- [x] MAIN branch created automatically for each school
- [x] Current year and term set on startup
- [x] All credentials printed to logs on startup (ASCII box)

---

### SM5.3 — CSV Test Data (2026-05-12) ✅
*26 CSV files for testing the bulk onboarding pipeline.*

- [x] `postman/test-data/students/` — 12 CSV files:
    - `students_valid.csv` — happy path, 5 rows
    - `students_empty.csv` — Phase 1: empty file
    - `students_no_email.csv` — email is optional for students
    - `students_minimal.csv` — minimal valid data
    - `students_with_ids.csv` — admission numbers provided
    - `students_invalid_email.csv` — Phase 1: bad email format
    - `students_invalid_dates.csv` — Phase 1: wrong date format
    - `students_invalid_gender.csv` — Phase 1: invalid enum
    - `students_invalid_phone.csv` — Phase 1: bad phone format
    - `students_class_not_found.csv` — Phase 2: `Grade 9/North` doesn't exist
    - `students_duplicate_adm.csv` — Phase 2: duplicate admission numbers
    - `students_large.csv` — Phase 1: 501 rows (exceeds 500-row limit)
- [x] `postman/test-data/staff/` — 14 CSV files:
    - `staff_valid.csv` — happy path, 5 rows
    - `staff_empty.csv` — Phase 1: empty file
    - `staff_missing_columns.csv` — Phase 1: required column missing
    - `staff_with_ids.csv` — employee numbers provided
    - `staff_with_assignments.csv` — valid teaching assignments
    - `staff_invalid_email.csv` — Phase 1: bad email format
    - `staff_invalid_date.csv` — Phase 1: wrong date format
    - `staff_invalid_gender.csv` — Phase 1: invalid enum
    - `staff_invalid_assignment.csv` — Phase 1: malformed assignment format
    - `staff_duplicate_email.csv` — Phase 2: email already registered
    - `staff_duplicate_emp.csv` — Phase 2: employee number already exists
    - `staff_class_not_found.csv` — Phase 2: class in assignment doesn't exist
    - `staff_subject_not_found.csv` — Phase 2: subject group name doesn't exist
    - `staff_large.csv` — Phase 1: 501 rows (exceeds 500-row limit)

---

### SM5.4 — Postman Collection (2026-05-12) ✅
*Replaced the old controller-based export with an actor-based collection covering all roles.*

- [x] `postman/generated/Psyllabus Platform API.postman_collection.json`: hand-maintained actor collection (logins updated 2026-12-12 to `username` and the current dev passwords)
- [x] Generator: `tools/export_postman_from_source.py` (PR #96; recursive controller discovery) writes `postman/generated/psyllabus-postman-collection.json`
- [x] **7 top-level folders:**
    - `0 - Smoke Tests` — 13 items: health (×2), logins (×5), refresh (×1), logouts (×5)
    - `1 - Platform Admin` — 10 items: login + 8 platform endpoints + profile
    - `2 - School Admin` — 73 items: login + 60 CRUD requests + 2 CSV upload requests
    - `3 - Teacher` — 12 items: login + assignments, grading, attendance, profile
    - `4 - Student` — 5 items: login + assignments, submissions, attendance
    - `5 - Parent / Guardian` — 7 items: login + children, attendance, notices
    - `6 - System / Public` — 1 item: unauthenticated health check
- [x] 32 collection variables including per-actor tokens, tenant IDs, school IDs, resource IDs
- [x] Collection-level prerequest script: auto-injects `X-Tenant-ID: stmary` for tenant-scoped requests
- [x] Login requests with test-script token capture into collection variables
- [x] CSV upload requests with `form-data` body referencing test data files
- [x] Stale files deleted: `psyllabus-dto-catalog.json`, `psyllabus-postman-export.json`
- [x] **Regeneration:** run `python3 tools/export_postman_from_source.py` from the project root after any controller changes

---

### SM5.5 — Manual Testing Guide (2026-05-12) ✅
*Comprehensive testing documentation for frontend developers and QA.*

- [x] `docs/MANUAL_TESTING.md` (moved from the root and refreshed 2026-12-12)
- [x] **Architecture overview:** Multi-tenancy model, actor roles, URL prefix table
- [x] **Prerequisites & startup:** Docker Compose, app startup, `.env` variables
- [x] **Credentials cheat sheet:** All 25+ seeded users across both schools in table form
- [x] **Infrastructure endpoints:** All 9 services (Postgres, Redis, RabbitMQ, Prometheus, Grafana, Loki, Alloy, custom health, actuator)
- [x] **Authentication flow:** Login request/response, all 5 auth endpoints
- [x] **Postman collection guide:** Folder structure, token variables, prerequest script, switching between schools
- [x] **Phase 1–5 walkthroughs:** What to test and what to expect at each phase
- [x] **CSV Upload deep dive (7 steps):** Template download → upload → poll job → completion report → error CSV → requeue → delete
- [x] **Expected results table:** All 26 test CSVs with expected status and reason
- [x] **CSV column reference:** Both student and staff CSVs — required/optional, format, valid values
- [x] **Guardian phone collision handling:** `COMPLETED_WITH_ERRORS`, download error report, re-upload
- [x] **Grading deep dive (7 steps):** Create → publish → view → submit → grade → view submissions → view grade
- [x] **Attendance testing:** Mark (teacher), view class (teacher), view own (student), view children (parent)
- [x] **Troubleshooting:** 12 common error scenarios with causes and fixes

---

### SM5.6 — Assignment Core (Pre-existing) ✅
- [x] `assignment/` package added; `assessment/` stubs left untouched.
- [x] Teacher CRUD for assignments plus DRAFT/ACTIVE/CLOSED/ARCHIVED lifecycle.
- [x] Student submission flow using frontend-uploaded attachment metadata.
- [x] Teacher grading flow.
- [x] RabbitMQ fan-out for assignment publication.

### SM5.7 — Grading Foundation (Pre-existing) ✅
- [x] `GradingScheme` and `GradingLevel` entities.
- [x] `resolveGrade` logic in `GradingSchemeService`.
- [x] Curriculum-linked grading scheme seeding.

---

### SM5.8 — Attendance Foundation (2026-05-13) ✅
- [x] Canonical attendance API under `/api/attendance/**` (5 endpoints).
- [x] Immutable same-day attendance marking for assigned teachers and admins with idempotency key.
- [x] Role-aware attendance retrieval for staff, parents, and students.
- [x] `AttendanceRecord` entity with tenant-scoping, academic term linking, and idempotency key.
- [x] `AttendanceSpecifications` for dynamic filtering with student-name search.
- [x] Bulk mark request validates all enrolled students are included.
- [x] Audit trail on all attendance writes and sensitive reads.
- [x] Archive automation via `MaintenanceService` — runs daily at 03:00 AM, deletes records for terms that ended more than 14 days ago.

---

### SM5.9 — API Performance: N+1 Elimination & DTO Enrichment ✅
*Systematic elimination of N+1 query patterns, sequential detail fetches, and missing display names across assignment, grading, class, student, and staff workflows.*

#### Tier 1 — Fix Frontend N+1 (High ROI) ✅
*Eliminates per-row queries in list endpoints. Batch counts via GROUP BY projections.*

- [x] **1.1 — Batch submission counts for assignment list**
    - `AssignmentSubmissionRepository.java`: Add `@Query` returning `assignmentId, pending, submitted, graded` counts grouped by `assignmentId IN :ids`.
- [x] **1.2 — Batch attachment counts for assignment list**
    - `AssignmentAttachmentRepository.java`: Add `@Query` returning `assignmentId, COUNT(*)` grouped by `assignmentId IN :ids`.
- [x] **1.3 — Batch grading level counts for scheme list**
    - `GradingLevelRepository.java`: Add `@Query` returning `schemeId, COUNT(*)` grouped by `schemeId IN :ids`.
- [x] **1.4 — Wire batch counts into AssignmentServiceImpl.listAssignments()**
    - Replace per-assignment `countByAssignmentIdAndTenantId()` with batch map lookup.
    - Populate `pendingCount`, `submittedCount`, `gradedCount` in non-optimized path.
- [x] **1.5 — Wire batch counts into GradingSchemeServiceImpl.listSchemes()**
    - Replace `loadLevels().size()` with batch map lookup.
    - Update `toSummaryResponse()` to accept `levelCount` as parameter.
- [x] **1.6 — Tests for Tier 1**
    - `AssignmentServiceImplTest`: Add test verifying submission counts populated from batch query.
    - `GradingSchemeServiceImplTest`: Add test verifying level count uses batch query.

#### Tier 2 — Logic Refactoring (Eliminate Sequential Reads) ✅
*Replaces 4–6 sequential DB lookups per detail view with single JPQL join queries or targeted repository methods.*

- [x] **2.1 — Optimize AssignmentServiceImpl detail responses**
    - `AssignmentServiceImpl.toAssignmentDetailResponse()`: Replace 4 sequential `findByIdAndTenantId` calls with a single JPQL `JOIN FETCH` query.
    - `AssignmentRepository.java`: Add `findDetailById()` returning populated DTO via constructor projection.
- [x] **2.2 — Optimize StudentAssignmentServiceImpl detail response**
    - `StudentAssignmentServiceImpl.toStudentAssignmentDetailResponse()`: Replace 6 sequential lookups with batched/bundled approach.
    - Batch-load related entities in `getAssignment()` before calling the response builder.
- [x] **2.3 — Fix N+1 attachment count in StudentAssignmentServiceImpl list**
    - `toStudentAssignmentResponse()` line 197: Replace per-assignment `countByAssignmentIdAndTenantId()` with batch map lookup.
- [x] **2.4 — Optimize ClassServiceImpl.getClassById()**
    - `TeacherAssignmentRepository.java`: Add `findClassTeacherByClassIdAndTenantId()` (functionally equivalent).
    - `ClassServiceImpl.getClassById()`: Use targeted method + batch student count.
- [x] **2.5 — Consolidate PlatformAdminServiceImpl dashboard KPIs**
    - `SchoolRepository.java`: Add `@Query` returning `status, COUNT(*) GROUP BY status`.
    - `ImportJobRepository.java`: Add `@Query` returning `status, COUNT(*) GROUP BY status`.
    - `PlatformAdminServiceImpl.getDashboardKpis()`: Replace 7 individual counts with 2 group queries.
- [x] **2.6 — Tests for Tier 2**

#### Tier 3 — DTO Enrichment (Not started) 🏗️
*Adds display-name fields to response DTOs that currently only return UUIDs, eliminating forced frontend round-trips.*

- [ ] **3.1 — StudentDetailResponse: add currentClassName**
    - Add `String currentClassName` field; populate in `StudentServiceImpl.getById()`.
- [ ] **3.2 — StaffDetailResponse: add subjectGroupName**
    - Add `String subjectGroupName` field; populate in `StaffServiceImpl`.
- [ ] **3.3 — ClassDetailResponse: add academicYearName**
    - Add `String academicYearName` field; populate in `ClassServiceImpl.getClassById()`.
- [ ] **3.4 — SubjectResponse: add subjectGroupName, subjectCategoryName**
    - Add display name fields; update `SubjectServiceImpl` list/detail methods.
- [ ] **3.5 — SubjectGroupResponse: add hodStaffName**
    - Add `String hodStaffName` field; populate when HOD assigned.

---

### SM5.11 — Enhanced Dev Seeding (Not started) 🏗️
*Checked 2026-12-12: `DevDataSeeder` doesn't seed profiles, assignments or submissions yet.*

*Extends DevDataSeeder so St. Mary's ships pre-loaded with a complete school profile, grading scheme, assignments, and submissions — no manual setup required. Riverside stays minimal for end-to-end flow testing.*

- [ ] **5.11.1 — Seed full school profile for St. Mary's**
    - After school creation, call `schoolService.updateSchoolProfile()` with complete dummy data (general, academic, enrollment, facilities, technology, policies, communication — matching the IGCSE PRIMARY setup).
    - Sets `curriculumType: IGCSE` so grading scheme auto-seeds via `CurriculumSelectedEvent`.
- [ ] **5.11.2 — Seed sample assignments for St. Mary's teachers**
    - Create assignments with varying statuses (DRAFT for EMP-0001, ACTIVE for EMP-0002, CLOSED for EMP-0003) using the assignment service.
    - At least 2 assignments per teacher, assigned to different subjects in Grade 1 East.
- [ ] **5.11.3 — Seed sample submissions for St. Mary's students**
    - Create submissions for ACTIVE/CLOSED assignments using the submission service.
    - Includes graded and ungraded submissions.
- [ ] **5.11.4 — Keep Riverside minimal**
    - Riverside stays as-is (no profile, no grading scheme, no assignments).
    - Used for testing the full manual flow: PATCH profile → select curriculum → seed scheme → fetch classes/subjects → create assignment → submit → grade.

---

---

### SM5.18 — Onboarding Email & First-Login Flow ✅ (PR #96, 2026-12-12)
*Built with design changes after a code review. The original plan used default "username = password" credentials, `@TransactionalEventListener` publishing and the Resend SDK. The review found that this leaked guessable passwords and could acknowledge emails that were never sent. What shipped:*

- [x] **5.18.1 — Admin temp password on provisioning**: 16-character random password from `TemporaryPasswordGenerator`; always passes the password policy and stays under BCrypt's 72-byte limit. The school-name format was dropped. `mustChangePassword = true`.
- [x] **5.18.2 — OnboardingNotificationService (platform path)**: `queueAdminWelcome` and `queueAdminPasswordSetConfirmation`, written to the **transactional outbox** inside the provisioning or reset transaction.
- [x] **5.18.3 — `welcome-admin.html`** and **5.18.4 — `welcome-admin-confirmation.html`** templates, with the `WELCOME_ADMIN` / `WELCOME_ADMIN_CONFIRMATION` types.
- [x] **5.18.5 — Wiring**: provisioning queues the welcome email. Completing the forced reset queues the confirmation, for school admins only.
- [x] **5.18.6 — Staff and student first login** (*changed*): random temporary password, emailed with the `ACCOUNT_WELCOME` template when the person has a real email address and the school can send email. Otherwise it's returned **once** in the create response (`credentials.initialPassword`). Every new account has `mustChangePassword = true`. The admin endpoint `POST /api/v1/admin/users/{userId}/reset-credentials` issues new credentials.
- [ ] **5.18.7 — Guardian verify flow** (`POST /api/auth/guardian/verify`): **not built.** Guardians get temporary credentials like everyone else. Phone-number login works only when the number is unique in the school.
- [x] **5.18.8 — Guardian welcome email** (*changed*): uses the shared `ACCOUNT_WELCOME` template; `guardian-welcome.html` was removed. Queued through the outbox, so a rolled-back CSV row sends nothing.
- [x] **5.18.9 — Dual-track routing** (*changed*): `MailSenderResolver` over SMTP. Platform templates use the platform account. Tenant templates need the school's email switch on and its own `RESEND_API_KEY` secret; otherwise they're skipped and logged.
- [x] **5.18.10 — DevDataSeeder**: seeded staff, students and guardians get `Teacher@123` / `Student@123` / `Parent@123` with no forced change. The startup banner matches.
- [x] **5.18.11 — Verification**: `./mvnw test` passes (80 tests), including Testcontainers Flyway V1→V21 and outbox-rollback tests.
- [ ] **5.18.12 — Manual email check against a real Mailtrap inbox** (provision a school → welcome email, force-reset → confirmation, CSV import → account emails). Still to do.

**Delivered alongside:** listener sends synchronously and records an email only after SMTP accepts it, with retries and then the DLQ; startup validates only the active email provider; the `@` password-policy bypass removed; V1 baseline migration (an empty database now migrates); Postman exporter discovers controllers recursively.

---

### SM5.12 — Exam Schedule Foundation (Current) 🏗️
*School admin manages exam schedules. Foundation for all exam grading.*

- [ ] **5.12.1 — Create exam/ package structure**
  - [ ] `enums/ExamType.java` — `MID_TERM, END_TERM`
  - [ ] `enums/ExamReleaseStatus.java` — `NOT_RELEASED, RELEASED`
  - [ ] `entities/ExamSchedule.java` — `id, tenantId, academicTermId, examType, releaseStatus, startDate, endDate, releasedAt, releasedBy`; indexes + unique constraint `(tenant_id, academic_term_id, exam_type)`
  - [ ] `repository/ExamScheduleRepository.java` — `findByIdAndTenantId`, `findAllByTenantIdAndAcademicTermIdIn`, `existsByAcademicTermIdAndExamTypeAndTenantId`
  - [ ] `dto/request/ExamScheduleCreateRequest.java` — `academicTermId, examType, startDate, endDate`
  - [ ] `dto/response/ExamScheduleResponse.java` — full detail with resolved term name, term number, year
- [ ] **5.12.2 — ExamScheduleService + impl**
  - Validate dates inside term range, start before end, unique per term+type
  - Create, list (by term/year), delete (reject if results exist), release (set RELEASED + audit)
  - Audit: `ACADEMIC_SETUP / EXAM_SCHEDULE` on create, `DELETE / EXAM_SCHEDULE` on delete, `UPDATE / EXAM_SCHEDULE` on release
- [ ] **5.12.3 — ExamScheduleController**
  - `POST /api/exam-schedules` (ADMIN)
  - `GET /api/exam-schedules` (ADMIN) — filter by termId, year
  - `DELETE /api/exam-schedules/{id}` (ADMIN) — only if no results exist
  - `POST /api/exam-schedules/{id}/release` (ADMIN) — release results to students
- [ ] **5.12.4 — Dev seeder update**
  - Pre-seed MID_TERM and END_TERM schedules for St. Mary's Term 1 2026
- [ ] **5.12.5 — Compilation verification**
  - `./mvnw compile -q` passes cleanly

---

### SM5.13 — Exam Results CSV Upload (Current) 🏗️
*Teachers download blank CSV templates, fill in scores, and upload. Re-upload allowed post-release.*

- [ ] **5.13.1 — ExamResult entity + repository**
  - `entities/ExamResult.java` — `id, tenantId, examScheduleId, studentId, subjectId, classId, score, maxScore, gradeLabel, feedback, uploadedBy, uploadedAt`; unique `(exam_schedule_id, student_id, subject_id, tenant_id)`
  - `repository/ExamResultRepository.java` — find by schedule/student/subject, released results, subject averages, grade distribution, paginated list
- [ ] **5.13.2 — CSV DTOs**
  - `ExamResultCsvRow` — input row parsed from CSV
  - `ExamResultUploadSummaryResponse` — total/success/error counts + per-row errors
  - `ExamResultRowError` — row number, admission number, reason
  - `ExamResultResponse` — full result with resolved names
  - `ExamGradeTemplateCsvRow` — template row with pre-filled subject/student data
- [ ] **5.13.3 — ExamResultService + impl**
  - `downloadTemplate(scheduleId, currentUserId)` — load teacher's assignments, enrolled students, generate CSV via Apache Commons CSV
  - `uploadResults(scheduleId, multipartFile, currentUserId)` — two-phase parse:
    - Phase 1: parse CSV, validate format (numeric scores, required columns, max 1000 rows). Zero DB calls.
    - Phase 2: validate `TeacherAssignment` per row, upsert `ExamResult`, resolve grade via `GradingSchemeService`, batch of 50. Allow re-upload even after release.
  - Audit: `TEMPLATE_DOWNLOAD / EXAM_RESULT` on download, `CREATE / EXAM_RESULT` on upload (log count only, no PII)
- [ ] **5.13.4 — ExamResultController**
  - `GET /api/exam-results/{scheduleId}/template` (STAFF) — returns CSV file
  - `POST /api/exam-results/{scheduleId}/upload` (STAFF) — multipart, returns summary
  - `GET /api/exam-results/{scheduleId}/results` (ADMIN) — paginated list
- [ ] **5.13.5 — CSV test data**
  - Create exam result CSV files for testing in `postman/test-data/exam-results/`
- [ ] **5.13.6 — Compilation verification**

---

### SM5.14 — Student Grade Visibility (Current) 🏗️
*Students see their exam results and combined grade summary across assignments and exams.*

- [ ] **5.14.1 — Grade response DTOs**
  - `grade/dto/response/StudentExamResultResponse.java` — exam result with schedule info, subject name, percentage, grade label
  - `grade/dto/response/StudentGradeSummaryResponse.java` — exam avg, assignment avg, combined avg, by-subject breakdown
- [ ] **5.14.2 — StudentGradeService + impl**
  - `getExamResults(currentUserId, termId, year)` — resolve student from JWT, query released exam results only
  - `getGradeSummary(currentUserId)` — merge exam averages (`ExamResultRepository`) + assignment averages (`AssignmentSubmissionRepository.findSubjectPerformanceByStudentId`)
- [ ] **5.14.3 — StudentGradeController**
  - `GET /api/student/grades/exams` (STUDENT) — filterable by term, year
  - `GET /api/student/grades/summary` (STUDENT) — combined overview
  - `GET /api/student/grades/report/download` (STUDENT) — CSV grade report
- [ ] **5.14.4 — Release guard**
  - Repository query enforces `ExamSchedule.releaseStatus = 'RELEASED'` — exam results never leak before release
- [ ] **5.14.5 — Compilation verification**

---

### SM5.15 — Teacher Grade Book (Current) 🏗️
*Teachers see a combined view of assignment and exam grades for their classes.*

- [ ] **5.15.1 — GradeBook response DTOs**
  - `grade/dto/response/GradeBookEntryResponse.java` — per-student row with `admissionNumber, studentName, List<SubjectGradeEntry>`
  - `grade/dto/response/SubjectGradeEntry.java` — per-subject: `assignmentAverage, gradedAssignments, midTermScore, midTermMaxScore, midTermGradeLabel, endTermScore, endTermMaxScore, endTermGradeLabel`
- [ ] **5.15.2 — GradeBookService + impl**
  - Validate teacher's `TeacherAssignment` for requested class
  - Load enrolled students, batch query assignment grades + exam results, merge per student × subject
- [ ] **5.15.3 — TeacherGradeBookController**
  - `GET /api/gradebook` (STAFF) — filter by classId, termId
  - `GET /api/gradebook/export` (STAFF) — CSV export
- [ ] **5.15.4 — Compilation verification**

---

### SM5.16 — Grade Analytics (Current) 🏗️
*Aggregated grade distribution, subject performance, and class summaries from assignment + exam data.*

- [ ] **5.16.1 — Populate analytics stubs**
  - Fill existing empty stubs in `analytics/` with real entities, DTOs, services
  - `dto/response/GradeDistributionResponse.java` — `gradeLabel, studentCount, percentage`
  - `dto/response/SubjectPerformanceResponse.java` — `subjectId, subjectName, averageScore, averagePercentage, totalStudents, gradedStudents, highestScore, lowestScore`
  - `dto/response/ClassPerformanceSummaryResponse.java` — `classId, className, enrolledStudents, overallAveragePercentage, totalAssessmentsGraded, List<SubjectPerformanceResponse>`
- [ ] **5.16.2 — GradeAnalyticsService + impl**
  - Aggregate from both `ExamResult` (released only) and `AssignmentSubmission` (GRADED)
  - `getGradeDistribution()` — GROUP BY gradeLabel, compute percentages
  - `getSubjectPerformance()` — per-subject averages
  - `getClassSummary()` — class-level rollup
  - `exportAnalytics()` — CSV serialization via Apache Commons CSV
- [ ] **5.16.3 — GradeAnalyticsController**
  - `GET /api/analytics/grades/distribution` (ADMIN, STAFF) — filter by class, subject, term, year
  - `GET /api/analytics/grades/subject-performance` (ADMIN, STAFF)
  - `GET /api/analytics/grades/class-summary` (ADMIN, STAFF)
  - `GET /api/analytics/grades/export` (ADMIN, STAFF) — CSV download
- [ ] **5.16.4 — STAFF scope enforcement**
  - Teachers auto-scoped to their `TeacherAssignment` classes
  - ADMIN unrestricted within tenant
- [ ] **5.16.5 — Compilation verification**

---

### SM5.17 — Grade Change Workflow (Current) 🏗️
*Three-party approval flow: Student requests change → Teacher reviews → HOD/Admin approves.*

- [ ] **5.17.1 — GradeChangeRequest infrastructure**
  - `enums/GradeChangeStatus.java` — `PENDING, TEACHER_REVIEWED, TEACHER_REJECTED, APPROVED, REJECTED`
  - `enums/GradeChangeSource.java` — `ASSIGNMENT, EXAM`
  - `entities/GradeChangeRequest.java` — `id, tenantId, sourceType, sourceId (submissionId or examResultId), oldScore, oldGrade, newScore, newGrade, reason, requestedBy (studentId), teacherReviewNotes, reviewedBy, reviewedAt, status, createdAt, updatedAt`
  - `repository/GradeChangeRequestRepository.java` — find by status, by student, by teacher, by reviewer
- [ ] **5.17.2 — GradeChangeRequest DTOs**
  - `dto/request/CreateGradeChangeRequest.java` — `sourceId, sourceType, reason`
  - `dto/request/TeacherReviewRequest.java` — `recommendedScore, notes`
  - `dto/request/ReviewDecisionRequest.java` — `approve/reject, notes`
  - `dto/response/GradeChangeRequestResponse.java` — full details with status history
- [ ] **5.17.3 — GradeChangeService + impl**
  - `requestChange(studentId, request)` — capture old score/grade from current submission/result, save PENDING
  - `teacherReview(requestId, teacherId, review)` — validate teacher owns the student's assignment/class, update status to TEACHER_REVIEWED or TEACHER_REJECTED
  - `approveChange(requestId, reviewerId)` — apply new score/grade to original record, status = APPROVED, audit
  - `rejectChange(requestId, reviewerId, reason)` — status = REJECTED, audit
- [ ] **5.17.4 — GradeChangeController**
  - `POST /api/grade-change-requests` (STUDENT) — request a grade change
  - `GET /api/grade-change-requests` (STAFF) — filter by status, own students only
  - `POST /{id}/teacher-review` (STAFF) — teacher reviews
  - `GET /api/grade-change-requests/pending-approval` (ADMIN) — pending HOD approval
  - `POST /{id}/approve` (ADMIN) — HOD approves (applies change)
  - `POST /{id}/reject` (ADMIN) — HOD rejects
- [ ] **5.17.5 — Block direct grade edits**
  - `AssignmentSubmission` and `ExamResult` — no public update endpoint after grading. All mutations go through the change request workflow
  - `@Version` optimistic locking on both entities to prevent race conditions
- [ ] **5.17.6 — Audit coverage**
  - Every status transition logged: who, when, old value, proposed value, reason
- [ ] **5.17.7 — Compilation verification**

---

### SM5.10 — Asynchronous Audit Export ✅
*Scaling audit log extraction using RabbitMQ and Redis.*

- [x] **Infrastructure Setup:**
    - [x] `AuditExportJob.java` entity & repository (lifecycle: QUEUED, PROCESSING, COMPLETED, FAILED).
    - [x] `AuditExportStatus.java` enum.
    - [x] RabbitMQ exchange `psyllabus.audit-export` and queue `psyllabus.audit-export.jobs` (+ DLQ).
- [x] **Producer Logic:**
    - [x] `AuditQueryService.export()` refactor: create job and publish to RabbitMQ.
    - [x] `AuditExportJobResponse.java` DTO.
- [x] **Consumer Logic (Virtual Threads):**
    - [x] `AuditExportListener.java`: Consume job, build `Specification` query.
    - [x] CSV generated with `CSVPrinter` (no separate `AuditExportProcessor` class).
    - [x] Redis storage: the CSV is stored as a string with a 24-hour TTL.
- [x] **API Endpoints:**
    - [x] `GET /api/platform/audit/export/{jobId}/status`: Polling for completion.
    - [x] `GET /api/platform/audit/export/{jobId}/download`: Secure CSV retrieval.

---

## SM6 — Messaging & Unified Communications 🏗️
- [/] **6.1 Bifurcated Infrastructure:**
    - [x] `SmsConfig.java` & `EmailConfig.java` in `common/config/` (email is SMTP via `SmtpMailConfiguration`).
    - [x] Per-school Resend API Key management (SM4.14 + `MailSenderResolver`).
    - [ ] Africa's Talking integration for schools (Client-to-Stakeholder only).
- [/] **6.2 Messaging CRUD & Persistence:**
    - [x] `Message.java` entity with `Auditable` and tenant-scoping (V8). Notice board: `POST /api/messages/notices`, `GET /api/messages/board`, `GET /api/messages/{id}`, `PATCH /api/messages/notices/{id}`.
    - [ ] Repository with time-based and user-based filtering.
    - [ ] Support for Single, Group, and Broadcast sends.
- [ ] **6.4 Security & Gating:**
    - [ ] `@RequireFeature` validation for SMS.
    - [/] `ScopeGuard` foundation exists in `common/security`; complete remaining access-scope integration where messaging needs it.
- [ ] **6.5 API Endpoints:**
    - [ ] `MessagingController` extending `BaseController`.
    - [ ] Standardized `ApiResponse` and `PageResponse` patterns.
- [ ] **6.6 Audit & Monitoring:**
    - [ ] Full audit trail in `psyllabus.audit`.
    - [ ] Confirmation cycles before final dispatch.

---

## SM7 — Infrastructure 📅
- [x] `logback-spring.xml` configuration (pretty console in dev; JSON in staging and prod; rolling `logs/psyllabus.log`).
- [x] `RequestIdFilter.java` (`X-Trace-ID` → MDC `traceId`).
- [x] `SwaggerConfig.java` (OpenAPI with bearer security scheme).
- [x] Docker Compose expansion: RabbitMQ, Prometheus, Grafana, Loki, Alloy. A local mail catcher was **not** added; dev uses a Mailtrap sandbox, because the SMTP client requires STARTTLS.
- [ ] `RateLimitInterceptor.java` (Bucket4j is a dependency but isn't wired up).
- [ ] CI pipeline (build + `./mvnw verify` on PRs) and a container image (Dockerfile).
- [ ] `HealthService` should read the real datasource URL instead of `spring.datasource.host/port`.

---

## Next up (hand-off notes)

In suggested order. Setup and architecture are in [docs/](docs/).

1. **Before the first production deploy of PR #96:** baseline any existing database for Flyway ([docs/DATABASE.md](docs/DATABASE.md#pointing-flyway-at-an-existing-database)) and work through [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md#pre-deployment-checklist).
2. **5.18.12**: run the manual email checks against a real Mailtrap inbox.
3. **SM5.12 → SM5.17**: exams, results, grade visibility, grade book, analytics, grade-change workflow. The spec is [docs/design/analytics-grades-exams.md](docs/design/analytics-grades-exams.md).
4. **SM5.9 Tier 3**: display names on detail DTOs (saves the frontend extra round trips).
5. **SM5.11**: richer dev seed (St. Mary's profile, assignments, submissions).
6. **SM7**: CI, Dockerfile, rate limiting, `HealthService` datasource fix.
7. **SM6**: SMS sending end to end, direct messaging, broadcast.
8. Decide whether to build the guardian self-verify flow (5.18.7) or drop it.

