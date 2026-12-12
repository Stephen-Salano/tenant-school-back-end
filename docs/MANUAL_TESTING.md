# Psyllabus Platform API — Manual Testing Guide

**Audience:** Frontend developers, QA engineers, and anyone testing the API who is not familiar with the Spring Boot backend codebase.

**Scope:** Dev environment only (`SPRING_PROFILES_ACTIVE=dev`). Set up and start the app first by following [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md). Production and staging need a different setup.

---

## Table of Contents

1. [Architecture Overview](#1-architecture-overview)
2. [Prerequisites & Startup](#2-prerequisites--startup)
3. [Credentials Cheat Sheet](#3-credentials-cheat-sheet)
4. [Infrastructure Endpoints](#4-infrastructure-endpoints)
5. [Authentication Flow](#5-authentication-flow)
6. [Postman Collection](#6-postman-collection)
7. [Phase 1 — Smoke Tests](#phase-1--smoke-tests)
8. [Phase 2 — Platform Admin Provisions a School](#phase-2--platform-admin-provisions-a-school)
9. [Phase 3 — School Admin Sets Up Academic Structure](#phase-3--school-admin-sets-up-academic-structure)
10. [Phase 4 — Bulk Onboarding (CSV Import)](#phase-4--bulk-onboarding-csv-import)
11. [Phase 5 — Assignments & Grading](#phase-5--assignments--grading)
12. [How to Test CSV Uploads in Detail](#how-to-test-csv-uploads-in-detail)
13. [How to Test Grading in Detail](#how-to-test-grading-in-detail)
14. [How to Test Attendance](#how-to-test-attendance)
15. [Troubleshooting](#troubleshooting)

---

## 1. Architecture Overview

### Multi-Tenancy

All schools share **one schema**, and every tenant-owned table has a `tenant_id` column (see [ARCHITECTURE.md](ARCHITECTURE.md#multi-tenancy)). In dev, every API request except the platform-only endpoints must carry the `X-Tenant-ID` header, so the system knows which school's data to access. In production the school comes from the subdomain instead.

```
Request → TenantFilter → [X-Tenant-ID: stmary] → TenantContext = St. Mary's school id → queries filtered by tenant_id
```

There are two seeded schools:

| Slug | School Name | Plan | Default Tenant Header |
|------|-------------|------|-----------------------|
| `stmary` | St. Mary's Academy | PROFESSIONAL | `X-Tenant-ID: stmary` |
| `riverside` | Riverside Academy | BASIC | `X-Tenant-ID: riverside` |

### Actor Roles

| Role | Who | Can Access |
|------|-----|-----------|
| **Platform Admin** | username `platform-admin` | All schools, all tenants. Logs in at `/api/platform/auth/login`; every `/api/platform/**` call also needs the `X-Platform-Key` header. |
| **School Admin** | `admin@stmary.ac.ke` | Own school's data only. Authenticated via JWT + `X-Tenant-ID`. |
| **Teacher** | Staff with username `EMP-0001` | Own assignments, own class attendance, own students. |
| **Student** | Enrolled student `ADM-00001` | Own assignments, own attendance. |
| **Parent / Guardian** | Guardian with phone `0712000001` | All children's data. |

### API URL Prefixes

| Prefix | Who Accesses It | Auth Method |
|--------|-----------------|-------------|
| `/api/platform/*` | Platform Admin only | JWT + `X-Platform-Key: dev-platform-key-change-in-prod` |
| `/api/auth/*` | Everyone | Public (login), JWT for others |
| `/api/health` | Everyone | Public, no headers |
| `/api/onboarding/*` | School Admin | JWT + `X-Tenant-ID` |
| `/api/*` (all others) | Role-gated | JWT + `X-Tenant-ID` |

---

## 2. Prerequisites & Startup

Follow [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md). In short:

```bash
cp .env.example .env            # then fill in DEV_SIGNING_KEY and the Mailtrap credentials
docker compose up -d
set -a; source .env; set +a
./mvnw spring-boot:run          # SPRING_PROFILES_ACTIVE=dev comes from .env
curl http://localhost:8080/api/health
```

The API listens on **port 8080** and the actuator on **port 9091**. The dev database is rebuilt and re-seeded on every start.

---

## 3. Credentials Cheat Sheet

The startup log prints the same list in a box. Tenant users log in at `POST /api/auth/login` with `X-Tenant-ID`. The `username` field also accepts an email address, or a phone number when exactly one account in the school uses it.

### Platform Admin
```
POST /api/platform/auth/login
Header: X-Platform-Key: dev-platform-key-change-in-prod
Body:   { "username": "platform-admin", "password": "PlatformAdmin@123" }
```

### St. Mary's Academy (`stmary`): primary test school

| Role | Username / Email | Password | Notes |
|------|-----------------|----------|-------|
| **School Admin** | `admin@stmary.ac.ke` | `Admin@123` | Login returns `passwordChangeRequired: true` (see §5) |
| **Teachers 1–8** | `EMP-0001` … `EMP-0008` | `Teacher@123` | All assigned to Grade 1 East, Term 1 2026 |
| **Students 1–6** | `ADM-00001` … `ADM-00006` | `Student@123` | Grade 1 East |
| **Students 7–12** | `ADM-00007` … `ADM-00012` | `Student@123` | Grade 1 West |
| **Parent 1** | `john.odhiambo@gmail.com` or `0712000001` | `Parent@123` | Guardian of Student 1 |
| **Parent 2** | `mary.hassan@gmail.com` or `0712000002` | `Parent@123` | Guardian of Student 2 |

### Riverside Academy (`riverside`): secondary test school

| Role | Username / Email | Password | Notes |
|------|-----------------|----------|-------|
| **School Admin** | `admin@riverside.ac.ke` | `Admin@123` | `passwordChangeRequired: true` |
| **Teachers 1–6** | `EMP-R001` … `EMP-R006` | `Teacher@123` | |
| **Students 1–10** | `ADM-R0001` … `ADM-R0010` | `Student@123` | 1–5 Grade 1 East, 6–10 Grade 1 West |
| **Parents** | see the startup banner | `Parent@123` | Guardians of students 1–6 |

Accounts you create yourself through the API or a CSV import get a **random temporary password**. It's emailed (to the Mailtrap sandbox in dev) when the school has its own Resend key configured. Otherwise the create response returns it **once** as `credentials.initialPassword`. Import reports never include passwords. To issue a new password: `POST /api/v1/admin/users/{userId}/reset-credentials` as the school admin.

### Seeded Data at a Glance

**St. Mary's Academy:**
- Academic years: 2025 (archived), 2026 (current)
- Terms: Term 1, Term 2, Term 3 per year
- Classes: Grade 1–3 × East/West (6 total)
  - Class key format: `Grade 1::East`, `Grade 1::West`, `Grade 2::East`, etc.
- Subjects: 10 (Mathematics, English, Kiswahili, Science, Social Studies, CRE, Art & Craft, PE, Music, Home Science)
- Subject Groups: Mathematics & Sciences, Languages, Humanities
- Subject Categories: Core, Elective
- Enrollments: Students 1–6 in Grade 1 East, Students 7–12 in Grade 1 West

**Riverside Academy:**
- Academic years: 2026 only (current)
- Classes: Grade 1–2 × East/West (4 total)
- Subjects: 8 (no Music, Home Science, PE)

---

## 4. Infrastructure Endpoints

| Service | URL | Login | Purpose |
|---------|-----|-------|---------|
| **Custom Health** | `http://localhost:8080/api/health` | None | Checks Postgres, Redis, RabbitMQ, Grafana, Loki, Alloy |
| **Actuator Health** | `http://localhost:9091/actuator/health` | None | Spring Boot health (port 9091) |
| **Flyway Status** | `http://localhost:9091/actuator/flyway` | None | Shows DB migration status |
| **RabbitMQ Management** | `http://localhost:15672` | `admin` / `admin` | Message queue UI. Watch `onboarding.import.jobs` queue during CSV uploads. |
| **Redis** | `redis://localhost:6379` | None (no password) | Tenant claims cache. Use `redis-cli` or Redis Insight to inspect `tenant:claims:*` keys. |
| **Prometheus** | `http://localhost:9090` | None | Metrics scrape target |
| **Grafana** | `http://localhost:3000` | `admin` / `admin` | Dashboards |
| **Loki** | `http://localhost:3100` | None | Log aggregation |
| **Alloy** | `http://localhost:12345` | None | Observability pipeline |

---

## 5. Authentication Flow

### How Login Works

**Request:**
```
POST /api/auth/login              ← platform admin: POST /api/platform/auth/login + X-Platform-Key, no X-Tenant-ID
Content-Type: application/json
X-Tenant-ID: stmary

{
  "username": "admin@stmary.ac.ke",
  "password": "Admin@123"
}
```

**Response:**
```json
{
  "accessToken": "eyJhbGc...",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "userId": "uuid-here",
  "username": "admin@stmary.ac.ke",
  "passwordChangeRequired": false,
  "changeToken": null
}
```

- The `accessToken` is a JWT. Use it as `Bearer <token>` in the `Authorization` header.
- A refresh token is set as an `HttpOnly` cookie automatically.
- Access tokens last **24 hours** in dev (`DEV_JWT_ACCESS_EXPR`) and 1 hour in prod.
- If `passwordChangeRequired` is `true`, `accessToken` is empty. Send `POST /api/auth/reset-required` with `{ "changeToken": "<changeToken>", "newPassword": "..." }` to set a password and receive real tokens. New passwords need upper case, lower case, a digit and a symbol.
- After login, fetch additional role-specific data via `GET /api/auth/claims`.

### All Auth Endpoints

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| `POST` | `/api/auth/login` | None | Login — returns JWT |
| `POST` | `/api/auth/refresh` | Cookie | Refresh access token using HttpOnly refresh cookie |
| `POST` | `/api/auth/logout` | Bearer | Invalidate session |
| `GET` | `/api/auth/claims` | Bearer | Get role-specific bootstrap data (enrollments, guardian links, etc.) |
| `POST` | `/api/auth/reset-required` | None (change token in body) | Complete a forced password change: `{ changeToken, newPassword }` |

---

## 6. Postman Collection

There are two collections:

| File | What it is |
|------|------------|
| `postman/generated/Psyllabus Platform API.postman_collection.json` | **Hand-maintained** collection: actor folders, token-capturing logins, seeded ids. Use it for the walkthroughs below. |
| `postman/generated/psyllabus-postman-collection.json` | **Generated** from the controllers by `python3 tools/export_postman_from_source.py`: every endpoint with example request bodies, one folder per feature. Not committed: generate it locally, and again after controller changes. |

Import with **File → Import → select the JSON file**. Logins in the hand-maintained collection must send `username` (not `identifier`), and the platform admin logs in at `/api/platform/auth/login` with username `platform-admin`.

### How the Collection is Organised

The hand-maintained collection is roughly organised by actor (some feature folders were added later):

```
0 - Smoke Tests          ← Run first: health checks + all role logins
1 - Platform Admin      ← Platform admin: school provisioning, KPIs
2 - School Admin         ← School admin: academic setup + CSV uploads
3 - Teacher              ← Teacher: assignments, grading, attendance
4 - Student              ← Student: view/submit assignments, attendance
5 - Parent / Guardian   ← Guardian: children, attendance, notices
6 - System / Public      ← Public: unauthenticated health check
```

### How Token Variables Work

Each folder starts with a **Login request** that automatically captures the JWT into a collection variable:

```
Folder 0 (Smoke Tests)   → sets {{platform_admin_token}}, {{school_admin_token}}, etc.
Folder 1 (Platform Admin) → uses {{platform_admin_token}} + X-Platform-Key
Folder 2 (School Admin)  → uses {{school_admin_token}} + X-Tenant-ID: stmary
Folder 3 (Teacher)        → uses {{teacher_token}} + X-Tenant-ID: stmary
Folder 4 (Student)        → uses {{student_token}} + X-Tenant-ID: stmary
Folder 5 (Parent)         → uses {{parent_token}} + X-Tenant-ID: stmary
```

**Important:** Run the **Smoke Tests folder first** (folder 0) to log in all actors. The login requests in other folders also work independently if you want to test a single actor.

### The Prerequest Script

The collection has a **collection-level prerequest script** that automatically adds `X-Tenant-ID: stmary` to every request that:
- Does NOT contain `/api/platform/`
- Does NOT contain `/api/auth/`
- Does NOT contain `/api/health`

You only need to manually set `X-Tenant-ID` for requests that target a different school (e.g., Riverside).

### Switching Between Schools

To test Riverside Academy instead of St. Mary's:

1. Open Postman's collection variables (eye icon next to the collection).
2. Change `stmary_tenant` to `riverside`.
3. Change `stmary_school_id` to Riverside's school UUID (fetch it from `GET /api/platform/schools` as Platform Admin).

---

## Phase 1 — Smoke Tests

**Actor:** Anyone
**Folder in Postman:** `0 - Smoke Tests`

### What to Test

Run all requests in folder 0 in order. They test infrastructure and auth infrastructure.

#### 1. Health Endpoints

**`GET /api/health`**
- No auth, no tenant header needed.
- Expected: `200 OK`, `status: "UP"`, all services listed.
- If any service is DOWN, the overall status is `"DOWN"` and the response code is `503`.

**`GET :9091/actuator/health`**
- No auth. Port is **9091** (Actuator port), not 8080.
- Spring Boot's built-in health indicator.

#### 2. Login Requests

Run all 5 login requests (Platform Admin, School Admin, Teacher, Student, Parent). Each one should return `200 OK` with an `accessToken` in the response body.

#### 3. Auth Endpoints

**`POST /api/auth/refresh`**
- No body needed. Uses the `refreshToken` HttpOnly cookie set by the login response.
- Expected: `200 OK` with a new `accessToken`.

**Logout requests (5x)**
- Each logs out the respective actor. Expected: `200 OK`.

---

## Phase 2 — Platform Admin Provisions a School

**Actor:** Platform Admin
**Folder in Postman:** `1 - Platform Admin`

### Context

In the dev environment, both schools (stmary and riverside) are already seeded. This phase demonstrates what a **new school onboarding** looks like — useful for testing the flow from scratch or onboarding a third school.

### How Onboarding a New School Works

The platform admin calls `POST /api/platform/schools` with the school details. The system:
1. Creates the school record (all schools share one schema).
2. Creates the school admin user.
3. Creates a default MAIN branch.
4. Returns the school ID.

### Request

```
POST /api/platform/auth/login   ← log in as platform admin first (folder 0)
```

```
POST /api/platform/schools
Header: X-Platform-Key: dev-platform-key-change-in-prod
Body:
{
  "name": "Greenfield Academy",
  "subdomainPrefix": "greenfield",
  "adminEmail": "admin@greenfield.ac.ke",
  "adminPhone": "+254700000000",
  "address": "Nairobi, Kenya",
  "planType": "BASIC",
  "adminFirstName": "Alice",
  "adminLastName": "Wanjiku",
  "adminPhone": "+254700000001"
}
```

**Response:**
```json
{
  "schoolId": "uuid-of-new-school",
  "adminId": "uuid-of-admin",
  "message": "School provisioned successfully"
}
```

After this, the school admin (`admin@greenfield.ac.ke`) can log in with password `Admin@123` and begin Phase 3.

### Other Platform Admin Requests

| Request | Description |
|---------|-------------|
| `GET /api/platform/schools` | List all schools on the platform |
| `GET /api/platform/schools/{schoolId}` | Get a specific school's details |
| `PATCH /api/platform/schools/{schoolId}/status` | Suspend or deactivate a school (`SUSPENDED`, `DEACTIVATED`) |
| `GET /api/platform/dashboard/kpis` | Platform-wide KPIs (active schools, total students, etc.) |
| `GET /api/platform/import-jobs` | Monitor all import jobs across all schools |
| `GET /api/platform/import-jobs/{jobId}` | Get a specific import job status |

---

## Phase 3 — School Admin Sets Up Academic Structure

**Actor:** School Admin
**Folder in Postman:** `2 - School Admin`

### Context

When a new school is onboarded (Phase 2), the school admin needs to set up the academic structure before any teaching can happen. In the **dev environment**, this is already done for stmary and riverside — but this phase documents how to verify it and how to set it up from scratch.

### The Setup Order

```
1. Set current academic year  →  2. Create terms  →  3. Create subject groups
→  4. Create subject categories  →  5. Create subjects
→  6. Create branches  →  7. Create classes
→  8. Assign teachers to classes  →  9. Enroll students in classes
→  10. Create grading scheme  →  11. Create grading levels
```

### Step-by-Step

#### 3a. Set the Current Academic Year

The seeded schools already have 2026 as the current year. To verify:

```
GET /api/academic/years/current
```

Expected: `year: "2026"`, `isCurrent: true`.

To set a different year as current:
```
PATCH /api/academic/years/{yearId}/current
```

#### 3b. Create Academic Terms

```
POST /api/academic/terms
{
  "academicYearId": "{{stmary_year_id}}",
  "name": "Term 1",
  "termNumber": 1,
  "startDate": "2026-01-05",
  "endDate": "2026-04-10"
}
```

To set the current term:
```
PATCH /api/academic/terms/{termId}/current
```

#### 3c. Create Subject Groups

Subject Groups categorise subjects (e.g., "Mathematics & Sciences", "Languages").

```
POST /api/academic/subject-groups
{
  "name": "Mathematics & Sciences",
  "description": "STEM subjects"
}
```

#### 3d. Create Subject Categories

Subject Categories define whether a subject is `Core` (mandatory) or `Elective`.

```
POST /api/subject-categories
{
  "name": "Core",
  "description": "Mandatory subjects"
}
```

#### 3e. Create Subjects

```
POST /api/subjects
{
  "name": "Mathematics",
  "code": "MATH",
  "subjectGroupId": "{{subject_group_id}}",
  "subjectCategoryId": "{{subject_category_id}}",
  "maxScore": 100,
  "passScore": 50
}
```

#### 3f. Create Branches (Optional)

Schools with multiple campuses use branches. The MAIN branch is created automatically on onboarding.

```
POST /api/v1/branches
{
  "name": "Main Campus",
  "code": "MAIN",
  "address": "123 School Road",
  "phone": "+254700000100",
  "email": "main@school.ac.ke",
  "contactPersonName": "Admin",
  "contactPersonPhone": "+254700000101"
}
```

#### 3g. Create Classes

**Important:** The `gradeLevel` and `streamName` combination must match your school's configuration. Check valid stream names first:

```
GET /api/classes/streams
```

Then create a class:
```
POST /api/classes
{
  "name": "Grade 1 East",
  "gradeLevel": "Grade 1",
  "streamName": "East",
  "academicYearId": "{{stmary_year_id}}",
  "branchId": "{{main_branch_id}}",
  "maxCapacity": 40
}
```

**Class key format:** The class key is `gradeLevel::streamName` (e.g., `Grade 1::East`). This key is used in CSV imports and in teacher assignments.

#### 3h. Assign Teachers to Classes

```
POST /api/teacher-assignments
{
  "staffId": "{{teacher1_id}}",
  "classId": "{{grade1_east_class_id}}",
  "subjectId": "{{math_subject_id}}",
  "academicTermId": "{{current_term_id}}",
  "isClassTeacher": true,
  "weeklyLessons": 6,
  "notes": null
}
```

#### 3i. Enroll Students in Classes

```
POST /api/classes/{classId}/enrollments/{studentId}
```

#### 3j. Create Grading Scheme

```
POST /api/grading/schemes
{
  "name": "KCPE-style",
  "curriculumType": "CBC",
  "description": "CBC grading based on mean score",
  "isDefault": true
}
```

#### 3k. Create Grading Levels

```
POST /api/grading/levels
{
  "schemeId": "{{grading_scheme_id}}",
  "name": "A",
  "minScore": 80,
  "maxScore": 100,
  "sortOrder": 1,
  "remarks": "Excellent"
}
```

Repeat for all levels (A, A-, B+, B, B-, C+, C, C-, D+, D, D-, E).

---

## Phase 4 — Bulk Onboarding (CSV Import)

**Actor:** School Admin
**Folder in Postman:** `2 - School Admin` (CSV upload requests at the bottom)
**Detailed Guide:** See [Section 12](#how-to-test-csv-uploads-in-detail) below.

This is the most complex phase. Read that section carefully before testing.

### Overview

The platform supports bulk importing of **Staff**, **Students**, and **Guardians** via CSV files. The import runs **asynchronously** via RabbitMQ.

**Flow:**
```
Upload CSV  →  Job Created (status: QUEUED)
  →  Listener picks it up  →  Phase 1 validation (in-memory)
  →  Phase 2 validation (DB checks)
  →  Batch persistence
  →  Job status: DONE / COMPLETED_WITH_ERRORS / FAILED
```

**Two-phase validation:**
- **Phase 1 (Format):** Zero DB calls. Checks file format, required columns, date format, email format, phone format, enum values. Runs immediately. If Phase 1 fails, the job is **FAILED** and stops.
- **Phase 2 (Reference):** Makes DB calls. Checks admission/employee number uniqueness, class keys, subject group names. Runs only if Phase 1 passes. If Phase 2 finds errors, the job continues processing valid rows and returns **COMPLETED_WITH_ERRORS**.

---

## Phase 5 — Assignments & Grading

**Actors:** Teacher (create/grade), Student (submit/view)
**Folder in Postman:** `3 - Teacher`, `4 - Student`

### Assignment Lifecycle

```
DRAFT  →  ACTIVE  →  CLOSED  →  ARCHIVED
```

- **DRAFT:** Created by teacher, not visible to students.
- **ACTIVE:** Published, visible to students, submissions accepted.
- **CLOSED:** Past due date or manually closed, no new submissions.
- **ARCHIVED:** Archived by admin.

### How to Create and Assign

See [Section 13 — How to Test Grading in Detail](#how-to-test-grading-in-detail).

---

## How to Test CSV Uploads in Detail

This section explains exactly how to upload CSV files, monitor the job, interpret results, and handle errors.

### CSV File Locations

| Type | Happy Path File | Error Files |
|------|---------------|-------------|
| Students | `postman/test-data/students/students_valid.csv` | `students_empty.csv`, `students_invalid_email.csv`, `students_invalid_dates.csv`, `students_invalid_gender.csv`, `students_invalid_phone.csv`, `students_class_not_found.csv`, `students_duplicate_adm.csv`, `students_no_email.csv`, `students_large.csv` (501 rows), `students_minimal.csv`, `students_with_ids.csv` |
| Staff | `postman/test-data/staff/staff_valid.csv` | `staff_empty.csv`, `staff_invalid_email.csv`, `staff_invalid_date.csv`, `staff_invalid_gender.csv`, `staff_missing_columns.csv`, `staff_duplicate_email.csv`, `staff_duplicate_emp.csv`, `staff_class_not_found.csv`, `staff_subject_not_found.csv`, `staff_invalid_assignment.csv`, `staff_large.csv` (501 rows), `staff_with_ids.csv`, `staff_with_assignments.csv` |

### Step 1 — Download the CSV Template

Before uploading, get the correct column headers:

```
GET /api/onboarding/templates/students   →  returns students_import_template.csv
GET /api/onboarding/templates/staff      →  returns staff_import_template.csv
```

The template includes **instructions in row 1** explaining optional fields, date format, and valid enum values. Do not include row 1 in your upload — start with the column header row.

### Step 2 — Upload the CSV

**Request:**
```
POST /api/onboarding/students/upload
Content-Type: multipart/form-data
X-Tenant-ID: stmary

Body (form-data):
  key: "file",  type: "file",  value: [select CSV file]
```

Or via curl:
```bash
curl -X POST http://localhost:8080/api/onboarding/students/upload \
  -H "Authorization: Bearer {{token}}" \
  -H "X-Tenant-ID: stmary" \
  -F "file=@postman/test-data/students/students_valid.csv"
```

**Response (immediate — 202 Accepted):**
```json
{
  "jobId": "uuid-of-import-job",
  "jobType": "STUDENT",
  "status": "QUEUED",
  "totalRows": 5,
  "processedRows": 0,
  "successRows": 0,
  "errorRows": 0,
  "progressPercent": 0,
  "createdAt": "2026-05-12T10:00:00"
}
```

The upload returns **immediately** — the processing happens asynchronously. Save the `jobId`.

### Step 3 — Monitor the Job

```
GET /api/onboarding/jobs/{jobId}
```

Poll this endpoint every 2–3 seconds until `completedAt` is non-null.

**Job Status Lifecycle:**
```
QUEUED  →  PROCESSING  →  DONE
                     →  COMPLETED_WITH_ERRORS
                     →  FAILED
```

| Status | Meaning |
|--------|---------|
| `QUEUED` | Received, waiting for listener |
| `PROCESSING` | Listener is processing batches |
| `DONE` | All rows imported successfully |
| `COMPLETED_WITH_ERRORS` | Some rows failed, some succeeded. Download the completion report to see which rows. |
| `FAILED` | Fatal error (Phase 1 failed). No rows were processed. |

### Step 4 — Download the Completion Report

Once the job is `DONE` or `COMPLETED_WITH_ERRORS`:

```
GET /api/onboarding/jobs/{jobId}/completion-report
```

Returns a **CSV file** with all original rows plus two extra columns:
- `outcome`: `SUCCESS` or `FAIL`
- `error_message`: Reason for failure (only for FAIL rows)

**Example completion report (students_valid.csv):**
```csv
first_name,last_name,date_of_birth,gender,admission_number,email,phone,...,outcome,error_message
Brian,Nakuru,14/05/2010,MALE,ADM-00013,brian.nakuru@school.ac.ke,+254722100001,...,SUCCESS,
Amina,Mohammed,22/08/2011,FEMALE,ADM-00014,amina.mohammed@school.ac.ke,+254722100002,...,SUCCESS,
...
```

### Step 5 — Download Error-Only CSV (COMPLETED_WITH_ERRORS only)

```
GET /api/onboarding/jobs/{jobId}/errors
```

Returns only the rows that failed, with the `error_message` column filled in.

### Step 6 — Re-queue a Failed Job

If the job is `COMPLETED_WITH_ERRORS` and you have fixed the data:

```
POST /api/onboarding/jobs/{jobId}/requeue
```

This re-runs Phase 2 validation against the DB for rows that previously failed. It uses the same raw data stored in the job — you do **not** need to re-upload the CSV.

### Step 7 — Delete a Job

```
DELETE /api/onboarding/jobs/{jobId}
```

### Expected Results for Test CSV Files

| CSV File | Expected Result | Reason |
|----------|----------------|--------|
| `students_valid.csv` | `DONE` | All rows are valid |
| `students_empty.csv` | `FAILED` | Phase 1: empty file (0 rows) |
| `students_invalid_email.csv` | `FAILED` | Phase 1: invalid email format |
| `students_invalid_dates.csv` | `FAILED` | Phase 1: wrong date format |
| `students_invalid_gender.csv` | `FAILED` | Phase 1: invalid gender enum |
| `students_invalid_phone.csv` | `FAILED` | Phase 1: invalid phone format |
| `students_class_not_found.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: `Grade 9/North` does not exist in seed data |
| `students_duplicate_adm.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: duplicate admission numbers |
| `students_no_email.csv` | `DONE` | Student email is optional |
| `students_large.csv` (501 rows) | `FAILED` | Phase 1: exceeds 500-row limit |
| `staff_valid.csv` | `DONE` | All rows valid |
| `staff_empty.csv` | `FAILED` | Phase 1: empty file |
| `staff_missing_columns.csv` | `FAILED` | Phase 1: required column missing |
| `staff_invalid_email.csv` | `FAILED` | Phase 1: invalid email format |
| `staff_duplicate_email.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: email already registered |
| `staff_duplicate_emp.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: employee number already exists |
| `staff_class_not_found.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: class in teaching_assignment does not exist |
| `staff_subject_not_found.csv` | `COMPLETED_WITH_ERRORS` | Phase 2: subject group name does not exist |
| `staff_large.csv` (501 rows) | `FAILED` | Phase 1: exceeds 500-row limit |

### CSV Column Reference

#### Student CSV Columns

| Column | Required | Format | Notes |
|--------|----------|--------|-------|
| `first_name` | Yes | Text | — |
| `last_name` | Yes | Text | — |
| `date_of_birth` | Yes | `DD/MM/YYYY` | e.g., `14/05/2010` |
| `gender` | Yes | `MALE` / `FEMALE` / `OTHER` | — |
| `admission_number` | No | Text | Leave blank → auto-generated (e.g., `ADM-00013`) |
| `email` | No | Valid email | Optional for students |
| `phone` | No | `0712345678` or `+254712345678` | — |
| `medical_conditions` | No | Text | — |
| `grade_level` | Yes | e.g., `Grade 1` | Must match school's grade setup |
| `stream_name` | Yes | e.g., `East` | Must match school's stream config |
| `guardian1_first_name` | Yes | Text | At least one guardian required |
| `guardian1_last_name` | Yes | Text | — |
| `guardian1_phone` | Yes | Phone format | — |
| `guardian1_email` | No | Valid email | — |
| `guardian1_relationship` | Yes | `FATHER` / `MOT H ER` / `GUARDIAN` / `AUNT` / `UNCLE` / `GRANDPARENT` / `SIBLING` / `OTHER` | — |
| `guardian2_*` | No | Same as above | Optional second guardian |

#### Staff CSV Columns

| Column | Required | Format | Notes |
|--------|----------|--------|-------|
| `first_name` | Yes | Text | — |
| `last_name` | Yes | Text | — |
| `email` | Yes | Valid email | Used as username |
| `phone` | Yes | Phone format | — |
| `gender` | Yes | `MALE` / `FEMALE` / `OTHER` | — |
| `employee_number` | No | Text | Leave blank → auto-generated (e.g., `EMP-0009`) |
| `hire_date` | Yes | `DD/MM/YYYY` | — |
| `subject_group_name` | No | Text | Must match an existing Subject Group |
| `teaching_assignments` | No | Semicolon-separated: `Subject\|Grade\|Stream` | e.g., `Mathematics\|Grade 1\|East;Science\|Grade 1\|East`. Stream is optional: `Science\|Grade 1\|` |
| `class_teacher_assignment` | No | One entry from `teaching_assignments` | e.g., `Mathematics\|Grade 1\|East` |
| `qualification` | No | Text | — |
| `specialization` | No | Text | — |
| `branch_code` | No | Text | Leave blank → MAIN branch |

### Guardian Phone Collision Handling

If two guardians in the same school have the **same phone number**, both are created successfully (Phase 1 and 2 pass), but the import job status becomes `COMPLETED_WITH_ERRORS`. The error report shows which rows had phone collisions.

The school admin should download the completion report and decide how to merge the duplicate guardians.

---

## How to Test Grading in Detail

### The Full Grading Workflow

```
Teacher creates assignment
  → Teacher publishes assignment
  → Student views assignment
  → Student submits assignment
  → Teacher views submissions
  → Teacher grades submission
  → Student views grade
```

### Step 1 — Teacher Creates an Assignment

Login as Teacher (EMP-0001).

```
POST /api/assignments
{
  "classId": "{{grade1_east_class_id}}",
  "subjectId": "{{math_subject_id}}",
  "academicTermId": "{{current_term_id}}",
  "title": "Algebra Basics Homework",
  "description": "Complete exercises 1-10 from Chapter 3",
  "assignmentType": "HOMEWORK",
  "maxScore": 50,
  "dueDate": "2026-06-01T23:59:59"
}
```

**Response:** `201 Created` with the assignment UUID. Save this as `{{assignment_id}}`.

Assignment is in `DRAFT` state — students **cannot see it** yet.

### Step 2 — Teacher Publishes the Assignment

```
PATCH /api/assignments/{assignmentId}/publish
```

**Response:** Assignment state changes to `ACTIVE`. Students can now see it.

Alternatively, include `"status": "ACTIVE"` in the create request to publish immediately.

### Step 3 — Student Views the Assignment

Login as Student (ADM-00001).

```
GET /api/student/assignments
```

Expected: List of active assignments for the student's class, including the one just published.

```
GET /api/student/assignments/{assignmentId}
```

Expected: Full assignment details including `maxScore`, `dueDate`, `description`.

### Step 4 — Student Submits the Assignment

```
POST /api/student/assignments/{assignmentId}/submit
{
  "textContent": "Here are my answers to the algebra homework. Exercise 1: x = 5, Exercise 2: y = 12..."
}
```

**Response:** `201 Created` with a submission UUID. Save this as `{{submission_id}}`.

A student can submit **once** only. Re-submitting returns `400 Bad Request`.

### Step 5 — Teacher Views Submissions

Login as Teacher (EMP-0001).

```
GET /api/assignments/{assignmentId}/submissions
```

Expected: List of all submissions for this assignment. Shows which students have submitted and their status.

```
GET /api/assignments/submissions/{submissionId}
```

Expected: Full submission details including `textContent`, `submittedAt`, `status`.

### Step 6 — Teacher Grades the Submission

```
POST /api/assignments/submissions/{submissionId}/grade
{
  "score": 45,
  "feedback": "Excellent work on the equations! Watch the sign convention in exercise 7."
}
```

**Response:** `200 OK`. The `GradingSchemeService.resolveGrade()` automatically computes the letter grade based on the configured grading scheme.

### Step 7 — Student Views the Grade

```
GET /api/student/assignments/{assignmentId}
```

Expected: Same response as Step 3, but now includes `score`, `letterGrade`, `feedback`, and `gradedAt`.

### Additional Assignment Endpoints

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/assignments` | List assignments (filterable by classId, subjectId, status) |
| `GET` | `/api/assignments/{id}` | Get assignment details |
| `PATCH` | `/api/assignments/{id}` | Update assignment (DRAFT only) |
| `PATCH` | `/api/assignments/{id}/close` | Manually close assignment (no more submissions) |
| `DELETE` | `/api/assignments/{id}` | Delete assignment (DRAFT only) |

### Grading Scheme Management (School Admin)

Teachers and students get grades from the **active grading scheme**. School admins manage schemes and levels:

```
POST /api/grading/schemes          ← Create a grading scheme
GET  /api/grading/schemes          ← List schemes
GET  /api/grading/schemes/{id}     ← Get scheme + levels
PATCH /api/grading/schemes/{id}    ← Update scheme
PATCH /api/grading/schemes/{id}/default   ← Set as school default
PATCH /api/grading/schemes/{id}/status    ← Activate/deactivate

POST /api/grading/levels           ← Create a grade level (A, B+, C, etc.)
GET  /api/grading/levels?schemeId=  ← List levels for a scheme
PATCH /api/grading/levels/{id}     ← Update a level
```

---

## How to Test Attendance

### Mark Attendance (Teacher)

Login as Teacher (EMP-0001). The teacher must have a `TeacherAssignment` for the class.

```
POST /api/attendance/mark
{
  "classId": "{{grade1_east_class_id}}",
  "date": "2026-05-12",
  "idempotencyKey": "att-2026-05-12-grade1-east",
  "records": [
    { "studentId": "{{student1_id}}", "status": "PRESENT" },
    { "studentId": "{{student2_id}}", "status": "ABSENT" },
    { "studentId": "{{student3_id}}", "status": "PRESENT" },
    { "studentId": "{{student4_id}}", "status": "EXCUSED" },
    { "studentId": "{{student5_id}}", "status": "PRESENT" }
  ]
}
```

- **`idempotencyKey`:** If you submit attendance for the same class+date with the same key, it updates the existing record. Use a stable key (e.g., `att-{date}-{className}`).
- **Status values:** `PRESENT`, `ABSENT`, `EXCUSED`, `LATE`.
- Only enrolled students in the class are valid.

### View Class Attendance (Teacher)

```
GET /api/attendance/class/{classId}?date=2026-05-12
```

### View Own Attendance (Student)

```
GET /api/attendance/student/{studentId}
```

### View Children's Attendance (Parent)

```
GET /api/attendance/children
```

Returns attendance for all children linked to the authenticated guardian.

---

## Troubleshooting

### 401 Unauthorized
- Token expired. Re-run the login request in folder 0 (Smoke Tests).
- Missing `Authorization: Bearer {{token}}` header.
- For Platform Admin: also missing `X-Platform-Key` header.

### 403 Forbidden
- Missing `X-Tenant-ID` header on tenant-scoped requests.
- Role not permitted for this endpoint (e.g., Student trying to access admin endpoints).
- School is `SUSPENDED` or `DEACTIVATED`.

### 404 Not Found
- Wrong UUID in the URL. Fetch the correct UUID from a list endpoint first.
- Endpoint path has changed. Check the controller.

### 422 / 400 Validation Error
- Check the `errors` field in the response body. It lists which fields are invalid and why.

### CSV Upload: 400 Bad Request
- File is not a valid CSV.
- Missing required columns.
- File too large (max 500 rows).

### CSV Upload: Job stays in QUEUED
- RabbitMQ might not be running. Check `docker compose ps`.
- The listener might have failed to start. Check application logs for `ImportJobNotificationListener`.

### Job is FAILED
- Phase 1 validation failed. Check the `errorDetails` in the job status response.
- Common causes: empty file, missing columns, invalid date format.

### Job is COMPLETED_WITH_ERRORS
- Phase 2 found some bad rows. Download `GET /api/onboarding/jobs/{jobId}/completion-report` to see which rows succeeded and which failed.

### Guardian Phone Collision
- The job succeeds overall but some rows have warnings about duplicate guardian phones. Both guardians are created. The school admin should merge them manually.

### All Health Checks Failing (503)
- Docker containers might have crashed. Run `docker compose ps` to check.
- The app might not be connected to the Docker network. Restart the app after `docker compose up -d`.

### Postgres / Redis / RabbitMQ Connection Refused
- Docker Compose not running. Run `docker compose up -d`.
- Port already in use by a local service. Stop the local service and restart Docker Compose.

### Application Won't Start
- Run `./mvnw compile` first to check for compilation errors.
- Check that `.env` is exported into the shell (`set -a; source .env; set +a`). The required variables are `DEV_DB_USERNAME`, `DEV_JWT_SECRET_KEY`, `DEV_SIGNING_KEY`, `TEST_MAILTRAP_USERNAME` and `TEST_MAILTRAP_PASSWORD`.
- More fixes are in [LOCAL_DEVELOPMENT.md → Troubleshooting](LOCAL_DEVELOPMENT.md#8-troubleshooting).

---

*Last updated: 2026-12-12. Regenerate the Postman collection whenever controllers change: run `python3 tools/export_postman_from_source.py` from the project root.*
