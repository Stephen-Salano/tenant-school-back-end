# Design specs

These are the engineering specs written **before** each feature was built. They explain the reasoning: the alternatives considered, the constraints, and the K-DPA requirements. They are **not** updated as the code changes. Where a spec and the code disagree, the code wins, and [../ARCHITECTURE.md](../ARCHITECTURE.md) describes the code as it is.

| Spec | Covers | Status |
|------|--------|--------|
| [onboarding-comms.md](onboarding-comms.md) | Per-tenant secrets and channel config (SM4.14); onboarding emails and first login (SM5.18) | SM4.14 built as specified. SM5.18 built with changes: SMTP instead of the Resend SDK, random temporary passwords for every account instead of "username = password", a transactional outbox instead of `@TransactionalEventListener`. The guardian self-verify endpoint was not built. |
| [assignments-breakdown.md](assignments-breakdown.md) | Overview of the assignments and grading feature | Built (SM5.6, SM5.7). |
| [assignments-architecture.md](assignments-architecture.md) | Detailed assignments design: entities, DTOs, RabbitMQ events, attachment metadata | Built (SM5.6). |
| [analytics-grades-exams.md](analytics-grades-exams.md) | Exam schedules, exam results CSV, grade book, grade analytics, grade change workflow | **Not started** (SM5.12–SM5.17). |
| [extend-attendance.md](extend-attendance.md) | Connecting physical access terminals to attendance | **Proposal only**: nothing built. |
