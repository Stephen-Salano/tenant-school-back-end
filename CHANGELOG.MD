# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Added (2026-12, PR #96 and the hand-off docs)
- **Email**: SMTP delivery (Resend in prod, Mailtrap sandbox in dev) replaces the Resend SDK. Platform emails use the platform account; school emails use the school's own Resend key and channel settings.
- **Email**: Transactional outbox (`outbox_messages`, V20) and `OutboxRelay`, so emails are queued in the same transaction as the change that triggers them.
- **Auth**: Random temporary passwords for every new account, delivered by the `ACCOUNT_WELCOME` email or returned once in the create response. New endpoint `POST /api/v1/admin/users/{userId}/reset-credentials`.
- **Onboarding**: Welcome email for school admins on provisioning, and a confirmation email after the first password change.
- **DB**: `V1__baseline_schema.sql`, so an empty database migrates from scratch; `V21` adds `import_jobs.row_outcomes`.
- **Tests**: Testcontainers PostgreSQL tests for fresh install, upgrade from V13 and outbox rollback.
- **Tooling**: `tools/export_postman_from_source.py`, which generates a Postman collection from the controllers.
- **Docs**: `docs/` with local development, architecture, configuration, database and deployment guides, the manual testing guide and the design specs; `.env.example`.

### Changed (2026-12)
- **Email**: The listener sends synchronously and marks a message processed only after SMTP accepts it. Failures retry, then go to the DLQ.
- **Config**: Startup validates only the active email provider's settings. Prod defaults to `EMAIL_PROVIDER=resend`.
- **Auth**: Phone-number login only works when exactly one account in the school uses the number.
- **Dev seed**: Seeded staff, students and guardians log in with `Teacher@123` / `Student@123` / `Parent@123`.

### Fixed (2026-12)
- **Security**: Guardians no longer get their email or phone number as a password, and the `@` exemption in the password policy is removed. Passwords over 72 bytes are rejected.
- **DB**: V11 referenced the wrong column (`admission_date` instead of the mapped `addmission_date`).
- **Infra**: `compose.yaml` no longer hard-codes a developer's home directory for Alloy logs. Prometheus now scrapes the management port (9091) and can reach the host on Linux.

### Added
- **Security**: Implemented `PlatformKeyFilter` to protect critical endpoints (`/api/schools/onboard`, `/api/platform/**`) using `X-Platform-Key`.
- **Security**: Added timing-safe comparison for API keys to prevent side-channel attacks.
- **Auth**: Comprehensive authentication flow with Refresh Tokens (rotation, hashing, and database storage).
- **Auth**: `RefreshToken` entity and repository for persistent session management.
- **Auth**: Timezone configuration for JWT tokens to ensure consistency across environments.
- **Infra**: Implementation of User and School controllers for platform administration.
- **Academic**: Initial implementation of `AcademicController` for academic year and term management.
- **Guardian**: Added `LinkGuardianRequest` for linking students to guardians.

### Fixed
- **Auth**: Aligned dashboard URLs with frontend route structures to resolve navigation issues.
- **Auth**: Prevented duplicate sessions by handling repeated login attempts correctly.
- **Auth**: Resolved `TenantContext` null pointer issues during authentication.
- **API**: Fixed various endpoint errors and improved error response consistency.

### Changed
- **Dependencies**: Upgraded to Spring Boot 3.5.9 and JJWT 0.13.0.
- **Security**: Tightened JWT validation including minimum key length and environment checks.

---

## [1.0.0] - 2026-06-30

### 🎉 Initial Release - Production Launch



---

## Release Notes

### Version 1.0.0 Highlights

---

## Versioning Strategy

This project uses [Semantic Versioning](https://semver.org/):

- **MAJOR** version (X.0.0): Incompatible API changes
- **MINOR** version (0.X.0): New features, backwards-compatible
- **PATCH** version (0.0.X): Backwards-compatible bug fixes

### Version Naming Convention
- **Unreleased**: Changes in `develop` branch not yet released
- **X.Y.Z-alpha**: Early testing, may have bugs
- **X.Y.Z-beta**: Feature-complete, testing for bugs
- **X.Y.Z-rc.N**: Release candidate, final testing
- **X.Y.Z**: Stable release

---

## Change Categories

Each release documents changes in these categories:

- **Added**: New features
- **Changed**: Changes in existing functionality
- **Deprecated**: Soon-to-be removed features
- **Removed**: Removed features
- **Fixed**: Bug fixes
- **Security**: Security improvements

---

## Roadmap


---

## Support

For questions about releases or to report issues:

---

## Contributors

Thanks to all contributors who made this release possible:

- [Stephen Salano] - Lead Backend Developer
- [Jeff James] - Lead Frontend Developer
- [Khadija Nur] - Business Lead

---

**Last Updated**: 2026-01-20