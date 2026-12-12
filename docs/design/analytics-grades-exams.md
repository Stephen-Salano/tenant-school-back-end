**Scope:** ExamSchedule, ExamResult (CSV upload/download), student grade visibility, grade analytics. **Excluded (already implemented):** `AssignmentService`, `GradingSchemeService`, `GradingLevelService`, assignment submission/grading endpoints.

---

## Package Layout

```
exam/
├── controller/   ExamScheduleController, ExamResultController
├── service/      ExamScheduleService, ExamResultService (interfaces)
│   └── impl/
├── entities/     ExamSchedule, ExamResult
├── repository/   ExamScheduleRepository, ExamResultRepository
├── dto/
│   ├── request/  ExamScheduleCreateRequest, ExamResultUploadRequest
│   └── response/ ExamScheduleResponse, ExamResultResponse, ExamResultCsvRow
└── enums/        ExamType, ExamReleaseStatus

grade/
├── controller/   StudentGradeController, TeacherGradeBookController
├── service/      StudentGradeService, GradeBookService (interfaces)
│   └── impl/
├── dto/
│   ├── request/  (none yet — grades come from exam upload + existing assignment grading)
│   └── response/ StudentGradeResponse, GradeBookEntryResponse, SubjectGradeSummaryResponse

analytics/
├── controller/   GradeAnalyticsController
├── service/      GradeAnalyticsService (interface)
│   └── impl/
├── dto/
│   └── response/ GradeDistributionResponse, SubjectPerformanceResponse,
│                 ClassPerformanceSummaryResponse, AnalyticsExportResponse
└── enums/        AnalyticsType  (GRADE, ATTENDANCE, FINANCIAL, TEACHER_PERFORMANCE — stubs for non-grade)
```

---

## 1. Exam Schedule

### Entity — `ExamSchedule`

```
exam_schedules
──────────────────────────────────────────
id              UUID PK
tenant_id       UUID NOT NULL
academic_term_id UUID NOT NULL  FK academic_terms
exam_type       VARCHAR(20)     ExamType enum: MID_TERM, END_TERM
release_status  VARCHAR(20)     ExamReleaseStatus: NOT_RELEASED, RELEASED
start_date      DATE NOT NULL
end_date        DATE NOT NULL
released_at     TIMESTAMP
released_by     UUID            staff_id
created_at, updated_at, created_by, updated_by (Auditable)

Index: (tenant_id, academic_term_id)
Unique: (tenant_id, academic_term_id, exam_type)  ← one mid-term and one end-term per term
```

### DTOs

```java
// Request
public record ExamScheduleCreateRequest(
    @NotNull UUID academicTermId,
    @NotNull ExamType examType,
    @NotNull LocalDate startDate,
    @NotNull LocalDate endDate
) {}

// Response
public record ExamScheduleResponse(
    UUID id,
    UUID academicTermId,
    String academicTermName,
    int termNumber,
    ExamType examType,
    ExamReleaseStatus releaseStatus,
    LocalDate startDate,
    LocalDate endDate,
    LocalDateTime releasedAt,
    int year  // derived from term's academic year
) {}
```

### Endpoints — `ExamScheduleController` (`/api/exam-schedules`)

|Method|Path|Role|Description|
|---|---|---|---|
|`POST`|`/`|ADMIN|Create exam schedule|
|`GET`|`/`|ADMIN|List schedules (filter: termId, year)|
|`DELETE`|`/{id}`|ADMIN|Delete unreleased schedule only|
|`POST`|`/{id}/release`|ADMIN|Release exam results to students/parents|

### Service: `ExamScheduleService`

**`createSchedule(request)`**

- Load term by `academicTermId + tenantId` — 404 if missing.
- Validate `startDate.isBefore(endDate)`.
- Validate dates fall within the term's `startDate`–`endDate` range.
- Check unique constraint: throw `DuplicateResourceException` if same `(tenantId, termId, examType)` exists.
- Save. Audit `ACADEMIC_SETUP / EXAM_SCHEDULE`.

**`listSchedules(termId, year, pageable)`**

- If `year` supplied and no `termId`: resolve all term IDs for that academic year first, then query by those IDs.
- Default year = current academic year (`AcademicYearRepository.findByTenantIdAndIsCurrentTrue`).
- Return sorted by `startDate ASC`.

**`deleteSchedule(id)`**

- Load by `id + tenantId`.
- Reject with `ValidationException` if `releaseStatus == RELEASED` — released exams cannot be deleted.
- Hard delete. Audit `DELETE / EXAM_SCHEDULE`.

**`releaseSchedule(id)`**

- Load by `id + tenantId`.
- Reject if already `RELEASED`.
- Set `releaseStatus = RELEASED`, `releasedAt = now()`, `releasedBy = currentStaffId`.
- Save. Audit `UPDATE / EXAM_SCHEDULE / "Released exam results for {examType} {termName}"`.

---

## 2. Exam Results (CSV Upload / Download)

### Entity — `ExamResult`

```
exam_results
──────────────────────────────────────────
id              UUID PK
tenant_id       UUID NOT NULL
exam_schedule_id UUID NOT NULL  FK exam_schedules
student_id      UUID NOT NULL   FK students
subject_id      UUID NOT NULL   FK subjects
class_id        UUID NOT NULL   FK school_classes
score           DECIMAL(6,2)
max_score       DECIMAL(6,2)
grade_label     VARCHAR(50)     resolved from tenant default grading scheme at upload time
feedback        TEXT            optional teacher comment from CSV
uploaded_by     UUID            staff_id
uploaded_at     TIMESTAMP

Unique: (exam_schedule_id, student_id, subject_id, tenant_id)
Index: (tenant_id, exam_schedule_id)
Index: (tenant_id, student_id)
```

### DTOs

```java
// Used internally when parsing CSV
public record ExamResultCsvRow(
    String admissionNumber,
    String studentName,   // display only, not used for lookup
    String subjectCode,
    String score,         // raw string — parse + validate in service
    String maxScore,
    String feedback
) {}

// Upload request — multipart
// POST /api/exam-results/{scheduleId}/upload
// Content-Type: multipart/form-data; field name = "file"

// Upload response (summary)
public record ExamResultUploadSummaryResponse(
    UUID scheduleId,
    int totalRows,
    int successRows,
    int errorRows,
    List<ExamResultRowError> errors
) {}

public record ExamResultRowError(
    int rowNumber,
    String admissionNumber,
    String reason
) {}

// Student-facing grade response
public record ExamResultResponse(
    UUID id,
    UUID examScheduleId,
    ExamType examType,
    String termName,
    int termNumber,
    int year,
    String subjectName,
    String subjectCode,
    String className,
    Double score,
    Double maxScore,
    Double percentage,
    String gradeLabel,
    String feedback
) {}

// CSV download row (for teacher grade entry template)
public record ExamGradeTemplateCsvRow(
    String admissionNumber,
    String firstName,
    String lastName,
    String className,
    String subjectCode,
    String subjectName,
    String score,         // blank — teacher fills in
    String maxScore,      // pre-filled from subject.maxScore
    String feedback       // blank — teacher fills in
) {}
```

### Endpoints — `ExamResultController`

|Method|Path|Role|Description|
|---|---|---|---|
|`GET`|`/{scheduleId}/template`|STAFF|Download blank CSV template for a schedule + teacher's classes|
|`POST`|`/{scheduleId}/upload`|STAFF|Upload completed CSV with grades|
|`GET`|`/{scheduleId}/results`|ADMIN|List all results for a schedule (paginated)|

Student-facing results live under the `grade/` package — see §3.

### Service: `ExamResultService`

**`downloadTemplate(scheduleId, currentUserId)`**

- Load `ExamSchedule` by `id + tenantId`.
- Load teacher's `TeacherAssignment` rows for current term via `TeacherAssignmentRepository.findResponsesByStaffId`.
- For each assignment: load enrolled students via `StudentClassEnrollmentRepository.findActiveStudentIdsByClassIdAndTenantId`, then hydrate student names + admission numbers.
- Build one CSV row per student per subject (teacher teaches). Pre-fill `maxScore` from `Subject.maxScore`. Leave `score`, `feedback` blank.
- Return `byte[]` (UTF-8 CSV). Controller sets `Content-Disposition: attachment; filename="exam-grades-{scheduleId}.csv"`.
- Audit `TEMPLATE_DOWNLOAD / EXAM_RESULT`.

**`uploadResults(scheduleId, multipartFile, currentUserId)`**

Phase 1 — parse + format validation (zero DB calls):

- Parse CSV using Apache Commons CSV. Reject if file is empty or > 1000 rows.
- Required columns: `admissionNumber`, `subjectCode`, `score`, `maxScore`.
- For each row: validate `score` and `maxScore` are numeric, `score >= 0`, `score <= maxScore`, `maxScore > 0`.
- Collect all row errors. If any format errors exist, return `ExamResultUploadSummaryResponse` immediately without touching the DB.

Phase 2 — reference validation + persistence (batched DB calls):

- Load schedule by `id + tenantId`. Reject if `releaseStatus == RELEASED` — cannot overwrite released results.
- Batch-load all students by `admissionNumber IN (...)` scoped to `tenantId`.
- Batch-load all subjects by `code IN (...)` scoped to `tenantId`.
- Validate teacher teaches the subject in a class containing that student (via `TeacherAssignmentRepository`). Flag row as error if not — prevents teachers uploading grades for other classes.
- For each valid row: upsert `ExamResult` (update if exists, insert if not — idempotent reupload).
- Resolve `gradeLabel` via `GradingSchemeService.resolveGrade(tenantId, score, maxScore)`.
- Collect per-row errors. Persist successful rows in batches of 50 (same `REQUIRES_NEW` batch pattern as onboarding).
- Return summary.
- Audit `CREATE / EXAM_RESULT / "Uploaded {successRows} exam results for schedule {scheduleId}"`.

**Note on RabbitMQ:** Exam result uploads are synchronous (unlike bulk student import) because: (a) row counts are bounded by class size × teacher subjects, typically <500 rows; (b) the teacher needs immediate feedback on which rows failed to fix and re-upload. No async queue needed here.

---

## 3. Student Grade Visibility

Students see grades from two sources: assignment submissions (already implemented via `AssignmentSubmission.gradeLabel`) and exam results (new). This section adds read-only endpoints for both.

### Endpoints — `StudentGradeController` (`/api/student/grades`)

|Method|Path|Role|Description|
|---|---|---|---|
|`GET`|`/exams`|STUDENT|Student's exam results (filterable by term, year)|
|`GET`|`/summary`|STUDENT|Overall grade summary — aggregated across assignments + exams|
|`GET`|`/report/download`|STUDENT|Download PDF/CSV grade report|

**Access guard:** All methods resolve `studentId` from `StudentRepository.findByUserIdAndTenantId(currentUserId, tenantId)`. Never accept `studentId` from request params.

**Release guard on exam results:** `ExamResult` is only visible to students when the linked `ExamSchedule.releaseStatus == RELEASED`. Query must join on this condition.

```java
// GET /api/student/grades/exams
// Query params: termId (optional), year (optional, defaults to current)
public record StudentExamResultResponse(
    UUID examResultId,
    ExamType examType,
    String termName,
    int termNumber,
    int year,
    String subjectName,
    String className,
    Double score,
    Double maxScore,
    Double percentage,
    String gradeLabel,
    String feedback,
    LocalDate examStartDate,
    LocalDate examEndDate
) {}

// GET /api/student/grades/summary
public record StudentGradeSummaryResponse(
    // Exam aggregates
    Double examOverallAverage,
    int totalExamResults,
    // Assignment aggregates (from existing AssignmentSubmission data)
    Double assignmentOverallAverage,
    int totalGradedAssignments,
    // Combined
    Double combinedAverage,
    List<SubjectGradeSummary> bySubject
) {}

public record SubjectGradeSummary(
    UUID subjectId,
    String subjectName,
    Double examAverage,       // null if no exam results
    Double assignmentAverage, // null if no graded assignments
    int examCount,
    int assignmentCount
) {}
```

**`StudentGradeService.getExamResults(currentUserId, termId, year)`**

- Resolve student. Resolve term IDs for year if needed.
- Query: `ExamResultRepository.findAllByStudentIdAndTenantIdAndScheduleReleased(studentId, tenantId, termIds)` — custom JPQL joining `ExamSchedule` on `releaseStatus = RELEASED`.
- Map to `StudentExamResultResponse`.

**`StudentGradeService.getGradeSummary(currentUserId)`**

- Load exam averages: `ExamResultRepository.findSubjectAveragesByStudentId(studentId, tenantId)` — GROUP BY subjectId.
- Load assignment averages: reuse `AssignmentSubmissionRepository.findSubjectPerformanceByStudentId` (already defined).
- Merge by `subjectId`. Compute combined average as weighted mean only if both present; otherwise use whichever is available.

---

## 4. Teacher Grade Book

Gives teachers a read view of their class grades (assignments + exams combined).

### Endpoints — `TeacherGradeBookController` (`/api/gradebook`)

|Method|Path|Role|Description|
|---|---|---|---|
|`GET`|`/`|STAFF|Grade book for teacher's classes (filter: classId, termId)|
|`GET`|`/export`|STAFF|Export grade book as CSV|

```java
// GET /api/gradebook?classId=...&termId=...
public record GradeBookEntryResponse(
    UUID studentId,
    String admissionNumber,
    String studentName,
    List<SubjectGradeEntry> subjects
) {}

public record SubjectGradeEntry(
    UUID subjectId,
    String subjectName,
    // Assignments
    Double assignmentAverage,
    int gradedAssignments,
    // Exams (null if no released exam results)
    Double midTermScore,
    Double midTermMaxScore,
    String midTermGradeLabel,
    Double endTermScore,
    Double endTermMaxScore,
    String endTermGradeLabel
) {}
```

**`GradeBookService.getGradeBook(currentUserId, classId, termId)`**

- Resolve staff from userId.
- Validate teacher has a `TeacherAssignment` for `classId + tenantId`.
- Load enrolled students via `EnrollmentRepository`.
- Load assignment grades: `AssignmentSubmissionRepository` grouped by studentId + subjectId.
- Load exam results: `ExamResultRepository` — only released schedules, scoped to `classId + termId + tenantId`.
- Merge. No N+1: all three loads are batch queries.

---

## 5. Grade Analytics

Analytics are scoped by type. Only `GRADE` analytics are implemented now. Others (`FINANCIAL`, `ATTENDANCE`, `TEACHER_PERFORMANCE`) are stubs — the enum and empty service methods can be declared but should not return data until implemented.

### Enum

```java
public enum AnalyticsType {
    GRADE,
    ATTENDANCE,
    FINANCIAL,
    TEACHER_PERFORMANCE
}
```

### Endpoints — `GradeAnalyticsController` (`/api/analytics/grades`)

|Method|Path|Role|Description|
|---|---|---|---|
|`GET`|`/distribution`|ADMIN, STAFF|Grade distribution (by class, subject, term)|
|`GET`|`/subject-performance`|ADMIN, STAFF|Average score per subject across a class/year|
|`GET`|`/class-summary`|ADMIN|Class-level performance summary across all subjects|
|`GET`|`/export`|ADMIN|Export analytics as CSV|

Query params shared across all analytics endpoints: `classId` (optional), `subjectId` (optional), `termId` (optional), `year` (optional, defaults to current). STAFF endpoints auto-scope to teacher's own classes; ADMIN sees all.

```java
// GET /api/analytics/grades/distribution
public record GradeDistributionResponse(
    String gradeLabel,
    long studentCount,
    Double percentage  // of total graded students
) {}

// GET /api/analytics/grades/subject-performance
public record SubjectPerformanceResponse(
    UUID subjectId,
    String subjectName,
    Double averageScore,
    Double averagePercentage,
    int totalStudents,
    int gradedStudents,
    Double highestScore,
    Double lowestScore
) {}

// GET /api/analytics/grades/class-summary
public record ClassPerformanceSummaryResponse(
    UUID classId,
    String className,
    int enrolledStudents,
    Double overallAveragePercentage,
    int totalAssessmentsGraded,
    List<SubjectPerformanceResponse> bySubject
) {}

// GET /api/analytics/grades/export
// Returns byte[] CSV. Controller sets Content-Disposition attachment header.
// No async queue — analytics export is synchronous (computed query, not large file).
```

**STAFF scope enforcement:** `GradeAnalyticsService` checks that `classId` (if provided) belongs to a `TeacherAssignment` for the current staff member. If no `classId` provided, scope to all classes the teacher teaches. Throw `InsufficientPermissionException` if attempting to query a class they don't teach.

**ADMIN scope:** No class restriction — all classes within `tenantId`.

**`GradeAnalyticsService.getGradeDistribution(classId, subjectId, termId, year)`**

- Aggregate from both `ExamResult` (released only) and `AssignmentSubmission` (status = GRADED).
- GROUP BY `gradeLabel`, COUNT students. Compute percentage from total graded count.

**`GradeAnalyticsService.exportAnalytics(classId, subjectId, termId, year)`**

- Call `getSubjectPerformance(...)` and serialize to CSV with Apache Commons CSV.
- Sanitize all cells (existing `sanitizeCsvCell` pattern from `AuditExportListener`).
- Return `byte[]`. No RabbitMQ.

---

## 6. Repository Methods Needed (new)

```java
// ExamScheduleRepository
Optional<ExamSchedule> findByIdAndTenantId(UUID id, UUID tenantId);
List<ExamSchedule> findAllByTenantIdAndAcademicTermIdIn(UUID tenantId, List<UUID> termIds);
boolean existsByAcademicTermIdAndExamTypeAndTenantId(UUID termId, ExamType type, UUID tenantId);

// ExamResultRepository
Optional<ExamResult> findByExamScheduleIdAndStudentIdAndSubjectIdAndTenantId(...);
List<ExamResult> findAllByExamScheduleIdAndTenantId(UUID scheduleId, UUID tenantId, Pageable pageable);

@Query("""
  SELECT er FROM ExamResult er
  JOIN ExamSchedule es ON es.id = er.examScheduleId
  WHERE er.studentId = :studentId AND er.tenantId = :tenantId
    AND es.releaseStatus = 'RELEASED'
    AND es.academicTermId IN :termIds
""")
List<ExamResult> findReleasedResultsByStudentId(...);

@Query("SELECT er.subjectId, AVG(er.score / er.maxScore * 100) ...")
List<Object[]> findSubjectAveragesByStudentId(UUID studentId, UUID tenantId);

@Query("SELECT er.gradeLabel, COUNT(er) FROM ExamResult er ...")
List<Object[]> findGradeDistribution(UUID tenantId, UUID classId, UUID subjectId, List<UUID> termIds);
```

---

## 7. Audit Events Required

|Action|Entity|When|
|---|---|---|
|`ACADEMIC_SETUP`|`EXAM_SCHEDULE`|Schedule created|
|`DELETE`|`EXAM_SCHEDULE`|Schedule deleted|
|`UPDATE`|`EXAM_SCHEDULE`|Results released|
|`TEMPLATE_DOWNLOAD`|`EXAM_RESULT`|Teacher downloads blank CSV|
|`CREATE`|`EXAM_RESULT`|Successful upload (log summary count in `details`, not student PII)|

---

## 8. Security Checklist

- Exam results are never visible to students/parents until `releaseStatus == RELEASED`. Enforce in repository query, not just service layer.
- Exam result upload validates teacher's `TeacherAssignment` before accepting any row — prevents cross-class grade injection.
- Analytics STAFF endpoints auto-scope to teacher's classes; no `classId` bypass.
- No student PII in audit log `details` — log counts and IDs only.
- CSV download filenames must not include student names — use `scheduleId` and `tenantId` in the filename.
- Grade report download for student (`/api/student/grades/report/download`) scoped strictly to authenticated student's own data; `studentId` resolved from JWT, never from request param.
