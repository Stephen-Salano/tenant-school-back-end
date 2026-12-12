# Psyllabus — Assignments & Grading Feature Breakdown

**MODE:** IMPLEMENT | **Status:** SM5 grading + assignment APIs implemented on this branch

---

## 1. Overview
The Assignments feature enables a full lifecycle for academic assessments, from teacher creation (Draft/Active) to student submission (Text/Attachment) and finally teacher grading (using CBC or Traditional schemes).

### Core Responsibilities
- **Frontend:** Handles binary uploads to Supabase, providing metadata (ID, URL, path, size, MIME type) to the backend.
- **Backend:** Manages metadata persistence, auditing, permission checks (Staff ↔ Class/Subject), submission tracking, grading logic, and event fan-out via RabbitMQ.

---

## 2. Key Architectural Decisions
| Decision | Detail |
|----------|--------|
| **Package** | Build a new `assignment/` package. Leave `assessment/` as legacy/empty scaffolding until a later cleanup pass. |
| **Grading Scheme** | Primary focus: **CBC** (Exceeds / Meets / Approaching / Below). |
| **Auto-Creation** | Schemes auto-triggered when `curriculumType = CBC` is saved (hooks into `CurriculumSelectedEvent`). |
| **Fan-out** | Async via RabbitMQ (`AssignmentPublishedEvent`) to create `PENDING` submissions for all students in a class. |
| **Subject Resolution** | UUID first, fallback to `name + tenantId` lookup. |
| **Enrollment Truth** | New `StudentClassEnrollment` table (Many-to-Many) to track student-class mapping. |

### Current Repo Truth
- `StudentClassEnrollment` migration, entity, repository, service, and controller already exist.
- Assignment RabbitMQ exchange/queues/bindings already exist in `RabbitMQConfig` and `RabbitMQConstants`.
- `grading/` is still scaffolding only; no entities, repositories, services, DTOs, or controllers are implemented yet.
- `assessment/` is also scaffolding only and should not be treated as completed assignment-domain work.

---

## 3. Implementation Phases

### Phase 0: Pre-flight & Infrastructure
*Unblocks all subsequent phases.*

#### 0.1 Student Class Enrollment
- **Entity:** `StudentClassEnrollment` (`student_id`, `class_id`, `tenant_id`, `academic_year_id`, `is_active`).
- **Repository:** `StudentClassEnrollmentRepository` with tenant-scoped queries.
- **Service:** `EnrollmentService` for enrolling/unenrolling and listing students.
- **Controller:** `EnrollmentController` at `/api/classes/{classId}/enrollments`.
- **Migration:** Backfill from `Student.currentClassId`.

#### 0.2 RabbitMQ Topology
- **Constants:** Add `ASSIGNMENT_EXCHANGE`, `ASSIGNMENT_PUBLISHED_QUEUE`, `SUBMISSION_RECEIVED_QUEUE`, `SUBMISSION_GRADED_QUEUE`.
- **Config:** Register beans in `RabbitMQConfig.java`.

---

### Phase 1: Grading Foundation (`grading/`)
*Dependencies for Phase 2 grade resolution.*

#### 1.1 Entities & Enums
- **GradingScheme:** `name`, `grading_system` (Enum: CBC, TRADITIONAL), `is_default`, `is_active`.
- **GradingLevel:** `label`, `min_percentage`, `max_percentage`, `sort_order`.

#### 1.2 Service Logic
- **Resolve Grade:** `GradingSchemeService.resolveGrade(tenantId, score, maxScore)` → returns label (e.g., "ME").
- **Event Listener:** `GradingSchemeEventListener` auto-creates CBC levels on curriculum selection.

#### 1.3 API
- **Controller:** `GradingSchemeController` at `/api/grading/schemes`.

---

### Phase 2: Assignment Package (`assignment/`)
*Main business logic for teacher/student interaction.*

#### 2.1 Domain Entities
- **Assignment:** Title, instructions, `max_score`, `due_date`, `status` (DRAFT, ACTIVE, etc.).
- **AssignmentAttachment:** Metadata for teacher-uploaded files.
- **AssignmentSubmission:** Tracks student work, score, grade, and feedback. **This is the canonical "Individual Submission" record that teachers fetch for grading.**
- **SubmissionAttachment:** Metadata for student-uploaded files (URLs/metadata provided by frontend).

#### 2.2 Teacher Flow (AssignmentService)
- `createAssignment()`: 
    - **Permission Check:** Verify via `TeacherAssignment` that the teacher actually teaches Subject X in Class A for the current term.
    - Save DRAFT + attachments.
- `publishAssignment()`: 
    - DRAFT → ACTIVE.
    - **Async Fan-out:** Trigger RabbitMQ to find all students in the class (via `StudentClassEnrollment`) and create `PENDING` submission records for each. This ensures the teacher sees exactly who hasn't submitted yet.
- `gradeSubmission()`: 
    - Ownership check → `resolveGrade()` → save → event.

#### 2.3 Student Flow (SubmissionService / QueryService)
- `listMyAssignments()`: Students see all `ACTIVE` or `GRADED` assignments linked to their class enrollments.
- `submitAssignment()`: 
    - Frontend handles Supabase upload.
    - Backend receives metadata (URL, file ID, path, size, MIME type) + optional text content.
    - Update `AssignmentSubmission` from `PENDING` to `SUBMITTED`.

---

## 4. API Alignment & Expected Structure
*Note: Backend implementations may optimize these structures.*

### Current Alignment Status
- `GET /api/student/assignments` is implemented.
- `POST /api/student/assignments/{id}/submit` is implemented.
- Teacher assignment CRUD/publish/close/archive and submission grading endpoints are implemented.
- Grading scheme CRUD/default/status endpoints are implemented.

### Proposed Endpoint Mapping
| Frontend | Backend (Proposed) | Status |
|----------|-------------------|--------|
| `GET /assignments` | `GET /api/student/assignments` | Implemented |
| `POST /assignments/{id}/submit` | `POST /api/student/assignments/{id}/submit` | Implemented |
| `POST /api/teachers/assignments` | `POST /api/assignments` | Implemented |
| `POST /api/grades` | `POST /api/assignments/submissions/{id}/grade` | Implemented |

---

## 5. K-DPA & Security Compliance
- **Data Isolation:** Every query must include `tenant_id` from `TenantContext`.
- **Minimization:** DTOs should not expose Supabase metadata unless necessary.
- **Audit:** All grade changes and assignment publications must be logged in `audit_logs`.
- **Personal Data:** Student submissions are PII; access is strictly limited to their teachers and parents (post-verification).
