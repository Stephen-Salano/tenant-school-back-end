 Psyllabus — Assignments Feature Architecture
**Mode: PLAN | Feature: Assignments (Teacher ↔ Student full lifecycle)**

---

## Table of Contents
1. [What Needs to Exist First (Setup Prerequisites)](#1-setup-prerequisites)
2. [Domain Overview & Package Placement](#2-domain-overview--package-placement)
3. [Enums](#3-enums)
4. [Entities & Relationships](#4-entities--relationships)
5. [Repositories](#5-repositories)
6. [DTOs — Requests & Responses](#6-dtos--requests--responses)
7. [Service Interfaces (with method signatures)](#7-service-interfaces)
8. [User Flows (Narrative)](#8-user-flows-narrative)
9. [Event-Driven Architecture (RabbitMQ)](#9-event-driven-architecture-rabbitmq)
10. [Attachment Metadata Contract](#10-attachment-metadata-contract)
11. [Text Submission Handling](#11-text-submission-handling)
12. [Grade Calculation for Dashboard](#12-grade-calculation-for-dashboard)
13. [Mermaid Diagrams](#13-mermaid-diagrams)
14. [application.yml Additions](#14-applicationyml-additions)
15. [Ordering — What to Build First](#15-build-ordering)

---

## 1. Setup Prerequisites

Before any assignments code is written, the following **must exist or be filled**. Each has a shell in the codebase but is empty.

### 1.1 `grading/` Package — Fill First

The `grading/` package has empty shells. Assignments depend on grading concepts (grade letters, score thresholds). Fill these first.

**`GradingScheme` entity fields needed:**
```
id (UUID), tenantId (UUID), name (String — "CBC Standard", "A-F"), isDefault (boolean)
```

**`GradingLevel` entity fields needed:**
```
id (UUID), schemeId (UUID), tenantId (UUID),
label (String — "A", "B+", "Exceeds Expectation"),
minPercentage (int), maxPercentage (int),
description (String nullable)
```

**`GradingSystem` enum — fill with:**
```java
public enum GradingSystem { CBC, TRADITIONAL }
```

**`GradingSchemeRepository` — extend JpaRepository, add:**
```java
Optional<GradingScheme> findByTenantIdAndIsDefaultTrue(UUID tenantId);
List<GradingLevel> findAllBySchemeIdAndTenantId(UUID schemeId, UUID tenantId);
```

**Why**: Every graded assignment needs to convert raw score → letter grade. `AssignmentSubmission` will hold a `gradeLetter` derived from the tenant's active grading scheme. The assignments service calls `GradingSchemeService.resolveGrade(tenantId, score, maxScore)` → returns `"A"`, `"B+"`, etc.

---

### 1.2 `assessment/` Package — Rename / Align

The existing `assessment/` package has empty shells for `Assessment` and `Grade`. **Do not fill these yet** — assignments are richer than a bare assessment record. The `Grade` entity in `assessment/` can eventually be used for exam/term grades (separate from assignment grades). For MVP, assignments carry their own grade inline on the submission.

Leave `assessment/` shells in place; build `assignment/` as a **new, independent package**.

---

### 1.3 Attachment Handling — Frontend Uploads, Backend Stores Metadata

The current assignments direction does **not** add backend-managed document upload/conversion work.

- Frontend uploads binary files to Supabase.
- Backend receives attachment metadata only (`id`, `url`, `path`, `size`, `mimeType`, optional original filename).
- Backend validates, persists, audits, and authorizes against that metadata.
- `StorageService` and Cloudinary are out of scope for SM5 unless requirements change later.

---

### 1.4 RabbitMQ — Topology Already Exists

The assignments exchange, DLX, queues, DLQs, and bindings already exist in:

- `common/config/RabbitMQConstants.java`
- `common/config/RabbitMQConfig.java`

Phase 2 should reuse this topology rather than treating it as new setup work.

---

### 1.5 Text Submission Handling

Student text submissions should remain plain persisted content on `AssignmentSubmission`.

- No text-to-file conversion dependency is part of SM5.
- If downloadable rendering is needed later, treat it as a follow-up requirement, not a prerequisite for assignment CRUD/submission/grading.

---

## 2. Domain Overview & Package Placement

```
assignment/
├── controller/
│   ├── AssignmentController.java         ← teacher-facing CRUD
│   └── StudentAssignmentController.java  ← student-facing views + submission
├── service/
│   ├── AssignmentService.java            ← interface
│   ├── AssignmentSubmissionService.java  ← interface
│   ├── AssignmentQueryService.java       ← interface (student dashboard queries)
│   └── impl/
│       ├── AssignmentServiceImpl.java
│       ├── AssignmentSubmissionServiceImpl.java
│       └── AssignmentQueryServiceImpl.java
├── entities/
│   ├── Assignment.java                   ← the assignment itself
│   ├── AssignmentAttachment.java         ← file(s) attached by teacher to assignment
│   ├── AssignmentSubmission.java         ← student submission record
│   └── SubmissionAttachment.java         ← file(s) submitted by student
├── repository/
│   ├── AssignmentRepository.java
│   ├── AssignmentAttachmentRepository.java
│   ├── AssignmentSubmissionRepository.java
│   └── SubmissionAttachmentRepository.java
├── dto/
│   ├── request/
│   │   ├── AssignmentCreateRequest.java
│   │   ├── AssignmentUpdateRequest.java
│   │   ├── GradeSubmissionRequest.java
│   │   └── SubmitAssignmentRequest.java
│   └── response/
│       ├── AssignmentResponse.java
│       ├── AssignmentDetailResponse.java
│       ├── AssignmentSummaryResponse.java  ← teacher manage tab card
│       ├── StudentAssignmentResponse.java  ← student list card
│       ├── StudentAssignmentDetailResponse.java
│       ├── SubmissionResponse.java         ← teacher grade submissions view
│       ├── GradeSubmissionResponse.java
│       └── StudentGradeSummaryResponse.java ← student dashboard grade summary
├── enums/
│   ├── AssignmentType.java
│   ├── AssignmentStatus.java      ← lifecycle of the assignment itself
│   ├── SubmissionStatus.java      ← lifecycle of the student's submission
│   └── SubmissionType.java        ← TEXT or ATTACHMENT
└── event/
    ├── AssignmentPublishedEvent.java
    ├── SubmissionReceivedEvent.java
    └── SubmissionGradedEvent.java
```

**Other packages touched:**
- `grading/` — `GradingSchemeService.resolveGrade()`
- `common/config/` — `RabbitMQConfig`, `RabbitMQConstants` (reuse existing topology)
- `messaging/` — new listeners for assignment events
- `staff/` — `StaffRepository` (find by userId to get staffId)
- `student/` — `StudentRepository` (find students by classId + tenantId)
- `academic/` — `TeacherAssignmentRepository` (which students does this teacher teach?)

---

## 3. Enums

### `AssignmentType`
```java
public enum AssignmentType {
    HOMEWORK, QUIZ, TEST, PROJECT, EXAM
}
```

### `DifficultyLevel` (already mapped from teacher UI)
```java
public enum DifficultyLevel {
    BEGINNER, INTERMEDIATE, ADVANCED
}
```

### `AssignmentStatus` (lifecycle of the published assignment)
```java
public enum AssignmentStatus {
    DRAFT,      // saved but not sent to students
    ACTIVE,     // live, students can see and submit
    CLOSED,     // past due, no more submissions accepted (can be set manually or auto)
    ARCHIVED    // soft-deleted
}
```

### `SubmissionStatus` (per student, per assignment)
```java
public enum SubmissionStatus {
    PENDING,    // student hasn't submitted yet
    SUBMITTED,  // submitted, awaiting teacher review
    GRADED      // teacher has graded it
}
```

### `SubmissionType`
```java
public enum SubmissionType {
    TEXT,       // student typed their answer
    ATTACHMENT, // student uploaded a file
    BOTH        // student submitted both (edge case we support)
}
```

---

## 4. Entities & Relationships

### 4.1 `Assignment`
```
assignments table
─────────────────────────────────────────────────────────────────
id (UUID PK)
tenant_id (UUID, NOT NULL) → FK schools
staff_id (UUID, NOT NULL)  → FK staff (the teacher who created)
subject_id (UUID, NOT NULL) → FK subjects
class_id (UUID, NOT NULL)  → FK school_classes (the target class)
academic_term_id (UUID)    → FK academic_terms (scopes to term)
title (VARCHAR 255, NOT NULL)
description (TEXT)
instructions (TEXT, nullable)
assignment_type (VARCHAR 20) → AssignmentType enum
difficulty_level (VARCHAR 20) → DifficultyLevel enum
max_score (INTEGER, NOT NULL, default 100)
due_date (TIMESTAMP, NOT NULL)
posted_at (TIMESTAMP)      → set when status moves to ACTIVE
status (VARCHAR 20)        → AssignmentStatus enum
created_at, updated_at, created_by, updated_by (from Auditable)

Indexes:
  idx_assignment_tenant       (tenant_id)
  idx_assignment_class_term   (class_id, academic_term_id)
  idx_assignment_staff        (staff_id)
  idx_assignment_status       (tenant_id, status)
```

**Relationships:**
- One `Assignment` → many `AssignmentAttachment` (files the teacher attaches for students to download)
- One `Assignment` → many `AssignmentSubmission` (one per student enrolled in that class)

---

### 4.2 `AssignmentAttachment`
```
assignment_attachments table
─────────────────────────────────────────────────────────────────
id (UUID PK)
tenant_id (UUID)
assignment_id (UUID, FK assignments)
file_name (VARCHAR 255)    → original filename e.g. "quadratic_solutions.pdf"
cloudinary_public_id (VARCHAR 512) → used to delete or fetch
cloudinary_url (TEXT)      → secure_url for download
content_type (VARCHAR 100) → "application/pdf", "image/png" etc
file_size_bytes (LONG)
uploaded_at (TIMESTAMP)
```

---

### 4.3 `AssignmentSubmission`
```
assignment_submissions table
─────────────────────────────────────────────────────────────────
id (UUID PK)
tenant_id (UUID, NOT NULL)
assignment_id (UUID, FK assignments)
student_id (UUID, FK students)
submission_status (VARCHAR 20) → SubmissionStatus enum
submission_type (VARCHAR 20)   → SubmissionType enum (set on submit)
text_content (TEXT, nullable)  → written submission text
text_file_cloudinary_id (VARCHAR 512, nullable) → if text was converted to file
text_file_url (TEXT, nullable)
submitted_at (TIMESTAMP, nullable)
score (INTEGER, nullable)      → set by teacher on grading
grade_letter (VARCHAR 10, nullable) → resolved from GradingScheme
feedback (TEXT, nullable)      → teacher's remarks
graded_at (TIMESTAMP, nullable)
graded_by (UUID, nullable)     → staff_id of grader

Unique constraint: (assignment_id, student_id, tenant_id)
  → one submission record per student per assignment

Indexes:
  idx_submission_assignment   (assignment_id, tenant_id)
  idx_submission_student      (student_id, tenant_id)
  idx_submission_status       (tenant_id, submission_status)
```

**Key design decision:** `AssignmentSubmission` is **created eagerly** when an assignment is published (status → ACTIVE). One row per enrolled student is inserted with `submission_status = PENDING`. This means the student always has a row — we never need to create it on first view; we only UPDATE it on submission and grading.

---

### 4.4 `SubmissionAttachment`
```
submission_attachments table
─────────────────────────────────────────────────────────────────
id (UUID PK)
tenant_id (UUID)
submission_id (UUID, FK assignment_submissions)
file_name (VARCHAR 255)
cloudinary_public_id (VARCHAR 512)
cloudinary_url (TEXT)
content_type (VARCHAR 100)
file_size_bytes (LONG)
uploaded_at (TIMESTAMP)
```

---

### Entity Relationship Diagram (text)
```
Subject ──────────────────────┐
SchoolClass ──────────────────┤
Staff ────────────────────────┤
AcademicTerm ─────────────────┤
                              ▼
                        Assignment
                         │       └──────── AssignmentAttachment (many)
                         │                    ↳ cloudinary_url (download by students)
                         │
                    many ▼
              AssignmentSubmission ←── Student
                    │
                    └──── SubmissionAttachment (many)
                               ↳ cloudinary_url (download by teacher/student)
```

---

## 5. Repositories

### `AssignmentRepository`
```java
public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    // Teacher — list own assignments with optional class filter
    Page<Assignment> findAllByStaffIdAndTenantId(UUID staffId, UUID tenantId, Pageable pageable);
    Page<Assignment> findAllByClassIdAndTenantId(UUID classId, UUID tenantId, Pageable pageable);
    Page<Assignment> findAllByStaffIdAndClassIdAndTenantId(UUID staffId, UUID classId, UUID tenantId, Pageable pageable);

    Optional<Assignment> findByIdAndTenantId(UUID id, UUID tenantId);

    // Student — all assignments for their class in a term
    Page<Assignment> findAllByClassIdAndAcademicTermIdAndTenantIdAndStatus(
        UUID classId, UUID academicTermId, UUID tenantId, AssignmentStatus status, Pageable pageable);

    // Stats for teacher dashboard
    long countByStaffIdAndTenantIdAndStatus(UUID staffId, UUID tenantId, AssignmentStatus status);
}
```

### `AssignmentSubmissionRepository`
```java
public interface AssignmentSubmissionRepository extends JpaRepository<AssignmentSubmission, UUID> {

    Optional<AssignmentSubmission> findByAssignmentIdAndStudentIdAndTenantId(
        UUID assignmentId, UUID studentId, UUID tenantId);

    Optional<AssignmentSubmission> findByIdAndTenantId(UUID id, UUID tenantId);

    // Teacher — list submissions for an assignment
    Page<AssignmentSubmission> findAllByAssignmentIdAndTenantId(UUID assignmentId, UUID tenantId, Pageable pageable);
    List<AssignmentSubmission> findAllByAssignmentIdAndTenantId(UUID assignmentId, UUID tenantId);

    // Student — all submissions (with status filter)
    Page<AssignmentSubmission> findAllByStudentIdAndTenantId(UUID studentId, UUID tenantId, Pageable pageable);
    Page<AssignmentSubmission> findAllByStudentIdAndTenantIdAndSubmissionStatus(
        UUID studentId, UUID tenantId, SubmissionStatus status, Pageable pageable);

    // Dashboard stats for student
    long countByStudentIdAndTenantIdAndSubmissionStatus(UUID studentId, UUID tenantId, SubmissionStatus status);

    // Batch-create on publish
    void saveAll(List<AssignmentSubmission> submissions); // inherited, explicitly document use

    // Teacher grade view — pending grading
    Page<AssignmentSubmission> findAllByAssignmentIdAndTenantIdAndSubmissionStatus(
        UUID assignmentId, UUID tenantId, SubmissionStatus status, Pageable pageable);

    // Grade summary queries for student dashboard
    @Query("""
        SELECT AVG(CAST(s.score AS double) / a.maxScore * 100)
        FROM AssignmentSubmission s
        JOIN Assignment a ON a.id = s.assignmentId
        WHERE s.studentId = :studentId AND s.tenantId = :tenantId
          AND s.submissionStatus = 'GRADED'
    """)
    Optional<Double> findOverallAverageByStudentId(@Param("studentId") UUID studentId,
                                                    @Param("tenantId") UUID tenantId);

    @Query("""
        SELECT s FROM AssignmentSubmission s
        JOIN Assignment a ON a.id = s.assignmentId
        WHERE s.studentId = :studentId AND s.tenantId = :tenantId
          AND s.submissionStatus = 'GRADED'
        ORDER BY s.gradedAt DESC
    """)
    List<AssignmentSubmission> findRecentGradedByStudentId(@Param("studentId") UUID studentId,
                                                            @Param("tenantId") UUID tenantId,
                                                            Pageable pageable);

    // Per-subject performance
    @Query("""
        SELECT a.subjectId, COUNT(s.id), AVG(CAST(s.score AS double) / a.maxScore * 100)
        FROM AssignmentSubmission s
        JOIN Assignment a ON a.id = s.assignmentId
        WHERE s.studentId = :studentId AND s.tenantId = :tenantId
          AND s.submissionStatus = 'GRADED'
        GROUP BY a.subjectId
    """)
    List<Object[]> findSubjectPerformanceByStudentId(@Param("studentId") UUID studentId,
                                                      @Param("tenantId") UUID tenantId);
}
```

### `AssignmentAttachmentRepository`
```java
public interface AssignmentAttachmentRepository extends JpaRepository<AssignmentAttachment, UUID> {
    List<AssignmentAttachment> findAllByAssignmentIdAndTenantId(UUID assignmentId, UUID tenantId);
    void deleteAllByAssignmentIdAndTenantId(UUID assignmentId, UUID tenantId);
}
```

### `SubmissionAttachmentRepository`
```java
public interface SubmissionAttachmentRepository extends JpaRepository<SubmissionAttachment, UUID> {
    List<SubmissionAttachment> findAllBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);
}
```

---

## 6. DTOs — Requests & Responses

### Requests

**`AssignmentCreateRequest`**
```java
public record AssignmentCreateRequest(
    @NotBlank @Size(max = 255) String title,
    @NotBlank String description,
    String instructions,                  // optional
    @NotNull AssignmentType assignmentType,
    DifficultyLevel difficultyLevel,
    @NotNull UUID classId,
    @NotNull UUID subjectId,
    UUID academicTermId,                  // nullable — defaults to current term
    @Min(1) @Max(1000) int maxScore,
    @NotNull LocalDateTime dueDate,
    List<AttachmentMetadataRequest> attachments
) {}
```

**`AssignmentUpdateRequest`** (PATCH semantics — all nullable)
```java
public record AssignmentUpdateRequest(
    String title,
    String description,
    String instructions,
    AssignmentType assignmentType,
    DifficultyLevel difficultyLevel,
    Integer maxScore,
    LocalDateTime dueDate,
    AssignmentStatus status            // allows DRAFT → ACTIVE, ACTIVE → CLOSED
) {}
```

**`GradeSubmissionRequest`**
```java
public record GradeSubmissionRequest(
    @NotNull @Min(0) int score,
    String feedback                    // optional teacher remarks
) {}
```

**`SubmitAssignmentRequest`** (text + optional attachment metadata)
```java
public record SubmitAssignmentRequest(
    String textContent,
    List<AttachmentMetadataRequest> attachments
    // SubmissionType resolved in service based on what arrives
) {}
```

---

### Responses

**`AssignmentResponse`** (teacher list card — Manage Assignments tab)
```java
public record AssignmentResponse(
    UUID id,
    String title,
    String description,
    AssignmentType assignmentType,
    DifficultyLevel difficultyLevel,
    UUID classId,
    String className,
    UUID subjectId,
    String subjectName,
    int maxScore,
    LocalDateTime dueDate,
    LocalDateTime postedAt,
    AssignmentStatus status,
    // stats for teacher manage card
    long totalSubmissions,
    long submittedCount,
    long gradedCount,
    Double averageScore             // nullable until grading begins
) {}
```

**`AssignmentDetailResponse`** (teacher view details popup)
```java
public record AssignmentDetailResponse(
    UUID id,
    String title,
    String description,
    String instructions,
    AssignmentType assignmentType,
    DifficultyLevel difficultyLevel,
    String className,
    String subjectName,
    int maxScore,
    LocalDateTime dueDate,
    LocalDateTime postedAt,
    AssignmentStatus status,
    List<AttachmentInfo> attachments
) {
    public record AttachmentInfo(String fileName, String downloadUrl, String contentType, long sizeBytes) {}
}
```

**`SubmissionResponse`** (teacher — Grade Submissions tab, one row per student)
```java
public record SubmissionResponse(
    UUID submissionId,
    UUID studentId,
    String studentName,
    String admissionNumber,
    String assignmentTitle,
    String className,
    LocalDateTime submittedAt,
    SubmissionStatus submissionStatus,
    SubmissionType submissionType,
    Integer score,
    Integer maxScore,
    String gradeLetter,
    String feedback
) {}
```

**`StudentAssignmentResponse`** (student list card — each status tab)
```java
public record StudentAssignmentResponse(
    UUID submissionId,
    UUID assignmentId,
    String title,
    String subjectName,
    String description,
    LocalDateTime dueDate,
    boolean isOverdue,
    LocalDateTime submittedAt,    // null if PENDING
    SubmissionStatus submissionStatus,
    String teacherName,
    int attachmentCount,
    // graded fields — null until graded
    Integer score,
    Integer maxScore,
    String gradeLetter,
    String feedback
) {}
```

**`StudentAssignmentDetailResponse`** (student detail page — all 3 states)
```java
public record StudentAssignmentDetailResponse(
    UUID submissionId,
    UUID assignmentId,
    String title,
    String subjectName,
    String className,
    AssignmentType assignmentType,
    LocalDateTime dueDate,
    LocalDateTime postedAt,
    boolean isOverdue,
    int maxScore,
    String gradingScale,               // e.g. "A-F"
    String description,
    String instructions,
    String teacherName,
    List<AssignmentDetailResponse.AttachmentInfo> teacherAttachments,
    SubmissionStatus submissionStatus,
    // submission details — null if PENDING
    LocalDateTime submittedAt,
    SubmissionType submissionType,
    String textContent,
    List<SubmissionAttachmentInfo> submittedFiles,
    // grading — null if not graded
    Integer score,
    String gradeLetter,
    String feedback,
    LocalDateTime gradedAt
) {
    public record SubmissionAttachmentInfo(
        String fileName,
        String downloadUrl,
        String contentType
    ) {}
}
```

**`StudentGradeSummaryResponse`** (student dashboard — Academic Overview card)
```java
public record StudentGradeSummaryResponse(
    Double overallAverage,              // percentage across all graded assignments
    Integer highestScore,               // raw score
    Integer lowestScore,
    List<SubjectPerformance> performanceBySubject,
    List<RecentAssessment> recentAssessments
) {
    public record SubjectPerformance(
        UUID subjectId,
        String subjectName,
        int assessmentCount,
        Double averagePercentage
    ) {}

    public record RecentAssessment(
        UUID submissionId,
        String assignmentTitle,
        String subjectName,
        Integer score,
        Integer maxScore,
        Double percentage,
        String gradeLetter,
        LocalDateTime gradedAt
    ) {}
}
```

**`RecentAssignmentCardResponse`** (student dashboard — Recent Assignments card)
```java
public record RecentAssignmentCardResponse(
    UUID submissionId,
    UUID assignmentId,
    String title,
    String subjectName,
    LocalDateTime dueDate,
    SubmissionStatus status
) {}
```

---

## 7. Service Interfaces

### `AssignmentService` (teacher-facing)
```java
public interface AssignmentService {

    /** Create assignment (DRAFT). Files uploaded separately via uploadAttachment(). */
    AssignmentResponse createAssignment(AssignmentCreateRequest request);

    /** Publish: moves DRAFT → ACTIVE, sets postedAt, fans out PENDING submissions to students. */
    AssignmentResponse publishAssignment(UUID assignmentId);

    /** PATCH semantics — partial update while in DRAFT only for SM5 */
    AssignmentResponse updateAssignment(UUID assignmentId, AssignmentUpdateRequest request);

    /** Soft-delete → ARCHIVED */
    void archiveAssignment(UUID assignmentId);

    /** Upload a teacher attachment for an existing assignment */
    AssignmentDetailResponse uploadAttachment(UUID assignmentId, MultipartFile file);

    /** Remove a single teacher attachment */
    void deleteAttachment(UUID attachmentId);

    /** Paginated list for teacher — Manage Assignments tab */
    PageResponse<AssignmentResponse> listMyAssignments(UUID classId, Pageable pageable);

    /** Detail popup */
    AssignmentDetailResponse getAssignmentDetail(UUID assignmentId);

    /** Grade Submissions tab — list all submissions for an assignment */
    PageResponse<SubmissionResponse> listSubmissions(UUID assignmentId, SubmissionStatus status, Pageable pageable);

    /** Grade a single submission */
    SubmissionResponse gradeSubmission(UUID submissionId, GradeSubmissionRequest request);

    /** Teacher dashboard stats */
    AssignmentDashboardStats getTeacherDashboardStats();
}
```

### `AssignmentSubmissionService` (student-facing write)
```java
public interface AssignmentSubmissionService {

    /** Student submits text content */
    StudentAssignmentDetailResponse submitText(UUID assignmentId, String textContent);

    /** Student submits a file attachment */
    StudentAssignmentDetailResponse submitFile(UUID assignmentId, MultipartFile file);

    /** Download a teacher's assignment attachment (returns pre-signed URL or redirects) */
    String getTeacherAttachmentDownloadUrl(UUID attachmentId);

    /** Download a student's own submitted file */
    String getSubmissionFileDownloadUrl(UUID submissionAttachmentId);
}
```

### `AssignmentQueryService` (student-facing read)
```java
public interface AssignmentQueryService {

    /** Student — paginated assignment list with status filter */
    PageResponse<StudentAssignmentResponse> listMyAssignments(
        SubmissionStatus status, UUID subjectId, String searchQuery, Pageable pageable);

    /** Student — detail page for one assignment */
    StudentAssignmentDetailResponse getMyAssignmentDetail(UUID assignmentId);

    /** Student dashboard — grade summary card */
    StudentGradeSummaryResponse getGradeSummary();

    /** Student dashboard — recent assignments card (last N) */
    List<RecentAssignmentCardResponse> getRecentAssignments(int limit);
}
```

---

## 8. User Flows (Narrative)

### 8.1 Teacher Creates an Assignment

```
Teacher POST /api/assignments (body: AssignmentCreateRequest)

1. AssignmentServiceImpl.createAssignment()
   a. TenantContext.getCurrentTenantId() → tenantId
   b. Verify staffId from SecurityContext principal (Staff record by userId)
   c. Verify classId belongs to this tenant (SchoolClassRepository)
   d. Verify subjectId belongs to this tenant (SubjectRepository)
   e. Verify teacher teaches this subject in this class (TeacherAssignmentRepository — optional for MVP)
   f. Resolve academicTermId → if null, use AcademicTermRepository.findByTenantIdAndIsCurrentTrue()
   g. Build Assignment entity → status = DRAFT, postedAt = null
   h. Save Assignment
   i. Return AssignmentResponse

2. (Separate call) Teacher saves attachment metadata:
   PUT /api/assignments/{id}/attachments
   a. Validate metadata: required URL/path/type/size fields present
   b. Save AssignmentAttachment record
   d. Return updated AssignmentDetailResponse
```

**Status at end:** `Assignment.status = DRAFT`, `postedAt = null`

---

### 8.2 Teacher Publishes (DRAFT → ACTIVE)

```
Teacher PUT /api/assignments/{id}/publish

1. AssignmentServiceImpl.publishAssignment()
   a. Load Assignment, verify it belongs to this staff + tenant
   b. Validate: dueDate must be in the future
   c. Set status = ACTIVE, postedAt = now()
   d. Save Assignment
   e. Publish AssignmentPublishedEvent to RabbitMQ
      → payload: { assignmentId, classId, tenantId, subjectId, dueDate }
   f. Return AssignmentResponse

2. [ASYNC — RabbitMQ listener: AssignmentPublishedListener]
   a. Load all students enrolled in classId (StudentRepository.findByCurrentClassIdAndTenantId)
   b. For each student: create AssignmentSubmission(status=PENDING, score=null)
   c. saveAll(submissions) → batch insert, not one per student
   d. (optional MVP notification — skip for now, add SMS/email later)
```

**Status at end:** `Assignment.status = ACTIVE`, one `AssignmentSubmission` row per enrolled student with `status = PENDING`

---

### 8.3 Student Views Their Assignments

```
Student GET /api/student/assignments?status=PENDING&subjectId=...&page=0

1. AssignmentQueryServiceImpl.listMyAssignments()
   a. TenantContext.getCurrentTenantId() → tenantId
   b. Get studentId from SecurityContext (Student record by userId)
   c. AssignmentSubmissionRepository.findAllByStudentIdAndTenantId(...) paginated
      (join-fetch Assignment so we get title, dueDate, subjectId in one query)
   d. Resolve isOverdue = dueDate.isBefore(now())
   e. Map to StudentAssignmentResponse list
   f. Return PageResponse
```

---

### 8.4 Student Submits an Assignment (Attachment Metadata Path)

```
Student POST /api/student/assignments/{assignmentId}/submit (body: { textContent?, attachments? })

1. AssignmentSubmissionServiceImpl.submitAssignment()
   a. tenantId from TenantContext, studentId from SecurityContext
   b. Load AssignmentSubmission (findByAssignmentIdAndStudentIdAndTenantId)
   c. Validate:
      - submission.status == PENDING (reject if already SUBMITTED or GRADED)
      - Assignment.status == ACTIVE (reject if CLOSED/ARCHIVED)
      - Assignment.dueDate — if overdue, still allow submission (late), flag it
      - Attachment metadata size/type are within allowed limits
   d. Save SubmissionAttachment metadata record(s)
   f. Update AssignmentSubmission:
      - submissionType = ATTACHMENT (or BOTH if textContent also present)
      - submissionStatus = SUBMITTED
      - submittedAt = now()
   g. Publish SubmissionReceivedEvent to RabbitMQ
      → payload: { submissionId, assignmentId, studentId, staffId, tenantId, submissionType }
   h. Return StudentAssignmentDetailResponse

2. [ASYNC — RabbitMQ SubmissionReceivedListener]
   a. Idempotency check: ProcessedMessageRepository.existsById(idempotencyKey)
   b. (MVP — skip email notification to teacher. Can be added later)
   c. Mark as processed
```

---

### 8.5 Student Submits an Assignment (Text Path)

```
Student POST /api/student/assignments/{assignmentId}/submit (body: { textContent })

1. Same validation as file path (a–c above)
2. Store text directly in `AssignmentSubmission.textContent`
3. submissionType = TEXT, submissionStatus = SUBMITTED
4. Publish SubmissionReceivedEvent
```

---

### 8.6 Teacher Reviews and Grades a Submission

```
Teacher GET /api/assignments/{assignmentId}/submissions?status=SUBMITTED
→ List of SubmissionResponse (student name, submitted at, submission type)

Teacher: View button → GET /api/assignments/submissions/{submissionId}
→ Full submission detail with attachment metadata URL (if attachment type)
   If TEXT type: return persisted text content directly

Teacher: Grade button → POST /api/assignments/submissions/{submissionId}/grade
Body: { score: 85, feedback: "Good work..." }

1. AssignmentServiceImpl.gradeSubmission()
   a. Load submission by id + tenantId
   b. Validate: submissionStatus == SUBMITTED
   c. Validate: score between 0 and assignment.maxScore
   d. Resolve gradeLetter: GradingSchemeService.resolveGrade(tenantId, score, maxScore)
      → loads tenant's default GradingScheme → finds matching GradingLevel → returns label
   e. Update submission:
      - score = request.score
      - gradeLetter = resolved letter
      - feedback = request.feedback
      - submissionStatus = GRADED
      - gradedAt = now()
      - gradedBy = current staff's staffId
   f. Save submission
   g. Publish SubmissionGradedEvent to RabbitMQ
      → payload: { submissionId, assignmentId, studentId, tenantId, score, gradeLetter, feedback }
   h. Return SubmissionResponse (with grade)

2. [ASYNC — SubmissionGradedListener]
   a. Idempotency check
   b. (MVP — skip notification. In production: queue SMS/email to student/guardian)
   c. Mark as processed
```

---

### 8.7 Student Views Graded Assignment

```
Student GET /api/student/assignments?status=GRADED
→ List of StudentAssignmentResponse cards showing score, gradeLetter, feedback

Student: View Details → GET /api/student/assignments/{assignmentId}
→ StudentAssignmentDetailResponse:
   - submissionStatus = GRADED
   - score, gradeLetter, feedback, gradedAt
   - teacherAttachments (original assignment files — still available)
   - submittedFiles (student's own submitted attachment metadata)
```

---

### 8.8 Student Downloads Their Submission

```
Student GET /api/student/submissions/{submissionAttachmentId}/download

If SubmissionType == ATTACHMENT:
  → Return SubmissionAttachment.url (or redirect/proxy using stored metadata)

If SubmissionType == TEXT:
  → Return persisted text content via the read/detail endpoint
```

---

## 9. Event-Driven Architecture (RabbitMQ)

### Queue Design
```
Exchange: psyllabus.assignments (direct)
DLX:      psyllabus.assignments.dlx

Queue: psyllabus.assignments.published     → key: assignment.published
  DLQ: psyllabus.assignments.published.dlq
  Purpose: Fan-out PENDING submissions to all enrolled students

Queue: psyllabus.assignments.submission    → key: assignment.submission.received
  DLQ: psyllabus.assignments.submission.dlq
  Purpose: Process submission receipt (idempotency, future notifications)

Queue: psyllabus.assignments.graded        → key: assignment.submission.graded
  DLQ: psyllabus.assignments.graded.dlq
  Purpose: Process grade receipt (future student/guardian notifications)
```

### Event Payloads

**`AssignmentPublishedEvent`** (published when DRAFT → ACTIVE)
```java
public record AssignmentPublishedEvent(
    String idempotencyKey,    // "published:{assignmentId}"
    UUID assignmentId,
    UUID classId,
    UUID tenantId,
    UUID subjectId,
    UUID staffId,
    LocalDateTime dueDate
) {}
```

**`SubmissionReceivedEvent`**
```java
public record SubmissionReceivedEvent(
    String idempotencyKey,    // "submission:{submissionId}"
    UUID submissionId,
    UUID assignmentId,
    UUID studentId,
    UUID staffId,             // teacher who owns the assignment
    UUID tenantId,
    SubmissionType submissionType
) {}
```

**`SubmissionGradedEvent`**
```java
public record SubmissionGradedEvent(
    String idempotencyKey,    // "graded:{submissionId}"
    UUID submissionId,
    UUID assignmentId,
    UUID studentId,
    UUID tenantId,
    int score,
    int maxScore,
    String gradeLetter,
    String feedback
) {}
```

### Listeners (in `messaging/listener/`)

**`AssignmentPublishedListener`**
```
@RabbitListener(queues = ASSIGNMENT_PUBLISHED_QUEUE)
@Transactional
public void onAssignmentPublished(AssignmentPublishedEvent event) {
  1. Idempotency check (ProcessedMessageRepository)
  2. Load all students by classId + tenantId (StudentRepository)
  3. Build AssignmentSubmission list (one per student, status=PENDING)
  4. submissionRepository.saveAll(submissions)
  5. Mark as processed
  — Retry: 3 attempts, exponential backoff (RabbitMQ container factory config)
  — On final failure: message lands in DLQ — platform admin reviews manually
}
```

**`SubmissionReceivedListener`**
```
@RabbitListener(queues = SUBMISSION_RECEIVED_QUEUE)
@Transactional
public void onSubmissionReceived(SubmissionReceivedEvent event) {
  1. Idempotency check
  2. MVP: log only
  3. Future: queue email/SMS to teacher
  4. Mark as processed
}
```

**`SubmissionGradedListener`**
```
@RabbitListener(queues = SUBMISSION_GRADED_QUEUE)
@Transactional
public void onSubmissionGraded(SubmissionGradedEvent event) {
  1. Idempotency check
  2. MVP: log only
  3. Future: queue email/SMS to student + guardian
  4. Mark as processed
}
```

### Retry & DLQ Strategy
- Container factory already configured: 3 attempts, exponential backoff 1s/2s/4s
- `defaultRequeueRejected = false` — failures go to DLQ, not re-queued indefinitely
- DLQ messages are **not automatically retried** — platform admin inspects and requeues manually (consistent with existing `OnboardingService.requeueJob()` pattern)
- All events use `idempotencyKey` + `ProcessedMessageRepository` — safe to retry

---

## 10. Attachment Metadata Contract

### Teacher Attachment Payload
Teacher-created assignments should persist attachment metadata supplied by the frontend upload flow.

```json
{
  "id": "supabase-file-id",
  "url": "https://...",
  "path": "assignments/teacher/.../worksheet.pdf",
  "mimeType": "application/pdf",
  "size": 245761,
  "originalFilename": "worksheet.pdf"
}
```

### Student Submission Attachment Payload
Student submissions use the same metadata-only pattern.

```json
{
  "id": "supabase-file-id",
  "url": "https://...",
  "path": "assignments/student/.../submission.pdf",
  "mimeType": "application/pdf",
  "size": 120441,
  "originalFilename": "submission.pdf"
}
```

### Backend Responsibilities
- Validate metadata presence and sane values before persistence.
- Store only the fields required for audit, display, and later retrieval.
- Authorize the teacher/student relationship before accepting attachment metadata.
- Treat the external object store as frontend-managed; backend does not upload or transform binary files in SM5.

---

## 11. Text Submission Handling

Text submissions stay as plain persisted content on `AssignmentSubmission`.

### MVP Rules
- Accept optional `textContent` alongside or instead of attachment metadata.
- Set `SubmissionType` to `TEXT`, `ATTACHMENT`, or `BOTH` from the request payload.
- Do not generate derived files or call storage infrastructure for text answers.
- If export/download of text is needed later, add it as a separate follow-up capability.

---

## 12. Grade Calculation for Dashboard

### `GradingSchemeService` — new method needed
```java
// In grading/service/GradingSchemeService.java
String resolveGrade(UUID tenantId, int score, int maxScore);
```

**Implementation:**
```
resolveGrade(tenantId, score, maxScore):
  1. Load default GradingScheme for tenant (cached @Cacheable("gradingSchemes"))
  2. Calculate percentage = (score / maxScore) * 100.0
  3. Find GradingLevel where minPercentage <= percentage <= maxPercentage
  4. Return level.label → "A", "B+", "Exceeds Expectation", etc.
  5. If no scheme configured: return "N/A"
```

### Student Grade Summary Calculation (AssignmentQueryServiceImpl)
```
getGradeSummary():
  1. All graded submissions for this student this term
  2. overallAverage = AVG(score/maxScore * 100) across all
  3. highestScore = MAX(score)
  4. lowestScore = MIN(score)
  5. performanceBySubject: GROUP BY subjectId → count, average
  6. recentAssessments: ORDER BY gradedAt DESC LIMIT 10
```

---

## 13. Mermaid Diagrams

### 13.1 Assignment Lifecycle State Machine
```mermaid
stateDiagram-v2
    [*] --> DRAFT : Teacher creates
    DRAFT --> ACTIVE : Teacher publishes
    DRAFT --> ARCHIVED : Teacher deletes
    ACTIVE --> CLOSED : Due date passed (auto) or manual
    ACTIVE --> ARCHIVED : Teacher archives
    CLOSED --> ARCHIVED : Admin cleanup
```

### 13.2 Submission Lifecycle State Machine
```mermaid
stateDiagram-v2
    [*] --> PENDING : Assignment published (fan-out)
    PENDING --> SUBMITTED : Student submits (text or file)
    SUBMITTED --> GRADED : Teacher grades
    GRADED --> [*]
```

### 13.3 Assignment Creation & Publish Flow
```mermaid
sequenceDiagram
    participant T as Teacher (Client)
    participant AC as AssignmentController
    participant AS as AssignmentService
    participant DB as PostgreSQL
    participant RMQ as RabbitMQ
    participant L as AssignmentPublishedListener
    participant SR as StudentRepository

    T->>AC: POST /api/assignments (create)
    AC->>AS: createAssignment(request)
    AS->>DB: INSERT assignment (status=DRAFT)
    AS-->>T: AssignmentResponse (DRAFT)

    T->>AC: PUT /api/assignments/{id}/attachments (metadata)
    AC->>AS: saveAttachmentMetadata(id, metadata)
    AS->>DB: INSERT assignment_attachments
    AS-->>T: AssignmentDetailResponse

    T->>AC: PUT /api/assignments/{id}/publish
    AC->>AS: publishAssignment(id)
    AS->>DB: UPDATE assignment status=ACTIVE, postedAt=now()
    AS->>RMQ: publish AssignmentPublishedEvent
    AS-->>T: AssignmentResponse (ACTIVE)

    RMQ-->>L: AssignmentPublishedEvent (async)
    L->>SR: findByCurrentClassIdAndTenantId(classId)
    L->>DB: INSERT assignment_submissions (one per student, PENDING)
```

### 13.4 Student Submission Flow
```mermaid
sequenceDiagram
    participant S as Student (Client)
    participant SC as StudentAssignmentController
    participant SS as SubmissionService
    participant DB as PostgreSQL
    participant RMQ as RabbitMQ
    participant SRL as SubmissionReceivedListener

    S->>SC: POST /submit (text + attachment metadata)
    SC->>SS: submitAssignment(assignmentId, request)
    SS->>SS: validate metadata, text, and submission status
    SS->>DB: INSERT submission_attachments
    SS->>DB: UPDATE assignment_submissions (SUBMITTED, submittedAt)
    SS->>RMQ: publish SubmissionReceivedEvent
    SS-->>S: StudentAssignmentDetailResponse

    RMQ-->>SRL: SubmissionReceivedEvent (async)
    SRL->>DB: ProcessedMessageRepository.save()
    Note over SRL: MVP: log only. Future: notify teacher
```

### 13.5 Teacher Grading Flow
```mermaid
sequenceDiagram
    participant T as Teacher (Client)
    participant AC as AssignmentController
    participant AS as AssignmentService
    participant GS as GradingSchemeService
    participant DB as PostgreSQL
    participant RMQ as RabbitMQ

    T->>AC: GET /assignments/{id}/submissions?status=SUBMITTED
    AC->>AS: listSubmissions(assignmentId, SUBMITTED)
    AS->>DB: findAllByAssignmentIdAndStatus
    AS-->>T: PageResponse<SubmissionResponse>

    T->>AC: POST /assignments/submissions/{id}/grade
    AC->>AS: gradeSubmission(submissionId, { score, feedback })
    AS->>GS: resolveGrade(tenantId, score, maxScore)
    GS-->>AS: "A" or "B+" etc
    AS->>DB: UPDATE submission (score, gradeLetter, feedback, status=GRADED, gradedAt)
    AS->>RMQ: publish SubmissionGradedEvent
    AS-->>T: SubmissionResponse (graded)

    Note over RMQ: Future: notify student + guardian via SMS/email
```

### 13.6 Full Assignment Journey
```mermaid
flowchart TD
    A[Teacher creates Assignment] -->|POST /api/assignments| B[status: DRAFT]
    B -->|Attach metadata| C[AssignmentAttachment metadata saved]
    C -->|Publish| D[status: ACTIVE, postedAt set]
    D -->|RabbitMQ event| E[Fan-out: AssignmentSubmission per student, status: PENDING]

    E --> F{Student action}
    F -->|Views assignments| G[GET student assignments list]
    F -->|Submits attachment metadata| H[SubmissionAttachment metadata saved]
    F -->|Submits text| I[Text stored in DB]

    H --> J[status: SUBMITTED]
    I --> J

    J -->|RabbitMQ event| K[SubmissionReceived processed idempotently]
    K --> L{Teacher action}
    L -->|Views submissions| M[GET assignment submissions]
    L -->|Uses stored attachment URL| N[Frontend fetches external file]
    L -->|Reads text| O[Text served from DB response]
    L -->|Grades| P[POST grade submision]

    P --> Q[score + gradeLetter + feedback saved]
    Q -->|RabbitMQ event| R[SubmissionGraded processed]
    Q --> S[status: GRADED]
    S --> T[Student sees grade on dashboard]
```

---

## 14. application.yml Additions

```yaml
# Assignments configuration
assignment:
  # Metadata constraints for teacher attachments and student submissions
  max-attachment-size-bytes: ${ASSIGNMENT_MAX_FILE_BYTES:10485760}  # 10MB
  allowed-content-types:
    - application/pdf
    - application/msword
    - application/vnd.openxmlformats-officedocument.wordprocessingml.document
    - image/jpeg
    - image/png
    - text/plain
  # Max assignments returned for dashboard recent card
  dashboard-recent-limit: 4

# Grading (used by GradingSchemeService)
grading:
  cache-ttl-minutes: 30  # grade schemes rarely change
```

**Bind with `@ConfigurationProperties`** in `assignment/config/AssignmentProperties.java`:
```java
@ConfigurationProperties(prefix = "assignment")
@Component
public record AssignmentProperties(
    long maxAttachmentSizeBytes,
    List<String> allowedContentTypes,
    int dashboardRecentLimit
) {}
```

---

## 15. Build Ordering

Follow bottom-up delivery. Each task is independently completable.

| Order | Task | Package | Depends on |
|-------|------|---------|------------|
| 1 | Fill `GradingScheme` + `GradingLevel` entities, repo, service stub | `grading/` | Nothing |
| 2 | Implement `GradingSchemeService.resolveGrade(...)` + CBC auto-seeding listener | `grading/` | Grading entities/repos |
| 3 | Reuse existing assignment RabbitMQ topology | `common/config/` | Already implemented |
| 4 | Create all enums | `assignment/enums/` | Nothing |
| 5 | Create `Assignment` entity + migration | `assignment/entities/` | Enums |
| 6 | Create `AssignmentAttachment` entity + migration | `assignment/entities/` | Assignment |
| 7 | Create `AssignmentSubmission` entity + migration | `assignment/entities/` | Assignment |
| 8 | Create `SubmissionAttachment` entity + migration | `assignment/entities/` | AssignmentSubmission |
| 9 | Create all 4 repositories | `assignment/repository/` | Entities |
| 10 | Create all request + response DTOs | `assignment/dto/` | Enums |
| 11 | `AssignmentService` interface + `AssignmentServiceImpl` (CRUD + publish + grade) | `assignment/service/` | Repos, DTOs, GradingSchemeService |
| 12 | `AssignmentSubmissionService` interface + impl (student submit) | `assignment/service/` | Assignment service |
| 13 | `AssignmentQueryService` interface + impl (student read + dashboard) | `assignment/service/` | Submission repo |
| 14 | Event POJOs (`AssignmentPublishedEvent` etc.) | `assignment/event/` | Enums |
| 15 | RabbitMQ Listeners (Published, Received, Graded) | `messaging/listener/` | Events, repos |
| 16 | `AssignmentController` (teacher-facing) | `assignment/controller/` | AssignmentService |
| 17 | `StudentAssignmentController` (student-facing) | `assignment/controller/` | QueryService, SubmissionService |

---

## Appendix: K-DPA Notes

- Student submission content is **personal data** — scoped per tenant, never returned cross-tenant
- Medical conditions are already guarded in `StudentController` — submission text has no similar guard but is scoped to the student + teacher relationship
- `gradedBy` is a staff ID — audit trail for who graded what is built-in on the entity
- Attachment metadata must stay tenant-scoped and only be visible to authorized participants in the assignment flow
- Supabase/external object storage ownership stays on the frontend integration side; backend responsibility is metadata validation, persistence, and authorization

---

*Document version: May 2026 — covers MVP scope. SMS/email notifications on submission/grading are deferred to the next sprint.*



---

```js
// Teacher: Create Assignment then sends to backend via the POST api call
// POST /api/teachers/assignments
// Headers: Authorization: Bearer {jwt}

const teacherPayload = {
  title: "Math Homework 1",
  description: "Complet exercises 1-10",
  classId: "class-8a",
  subjectName: "Mathematics",
  dueDate: "2026-04-25T23:59:00Z",
  maxScore: 100,
  instructions: "Show all work",
  type: "homework",

  // uploaded by the frontend first; backend receives only metadata
  attachments: [
    {
      id: "file-uuid",
      originalFilename: "questions.pdf",
      size: 245760,
      mimeType: "application/pdf",
      path: "assignments/teacher-1/file-uuid",
      url: "https://xxx.supabase.co/storage/v1/object/public/assignments/...",
    },
  ],
};
```

```js
// Student: Submit Assignment, post request sent to backend
// POST /api/assignments/{id}/submissions
// Headers: Authorization: Bearer {jwt}

const studentSubmissionPayload = {
  textContent: "My answers to the questions",
  attachments: [
    {
      id: "file-uuid",
      originalFilename: "my-answer.pdf",
      size: 156432,
      mimeType: "application/pdf",
      path: "submissions/assignment-1/student-1/file-uuid",
      url: "https://xxx.supabase.co/storage/v1/object/public/submissions/...",
    },
  ],
};
```
