# Psyllabus — Onboarding Comms & Per-Tenant Channel Config
## Backend Engineering Spec (SM4.14 + SM5.18 revision)
_Last updated: June 2026 | Author: architecture review_

---

## 1. Problem Statement

The current system has no outbound communication to new school users. Platform admins provision a school and the temp password only appears in the API response body — nothing goes to the admin's email. Every email also routes through a single shared Resend account, making per-school quota management impossible.

This spec covers:
1. **Channel configuration per tenant** — which services a school has enabled and which API keys it holds
2. **Who sends what and from where** — platform pays to onboard admins; schools pay for everything else
3. **First-time login for every user type** — admin, staff, student, guardian
4. **What happens when a school has no channel configured** — graceful fallback, not a broken flow

---

## 2. Core Design Decisions

| Decision | Choice | Rationale |
|---|---|---|
| Admin welcome email sender | **Platform's Resend key** | We provisioned them; they haven't set up anything yet. One-time cost we absorb. |
| All other outbound (staff, student, guardian) | **School's own Resend/AT key** | Quota is theirs. We just plumb the credentials. |
| School with no channel configured | **Silent skip + dashboard badge** | No broken flows. Log warning. Staff/students use default passwords instead. |
| Guardian with no email | **ID number + child's admission number as second factor** | Covers guardians who never gave an email. No email required. |
| Secrets storage (now) | **Plaintext in DB, scoped to tenantId** | Simple. Vault sidecar is an SM7 concern. |
| Email enable/disable per tenant | **`TenantChannelConfig` toggle flags** | Simple boolean per channel; respected before any send. |
| Temp password format | **`Welcome-{sanitizedSchoolName}-{8 random alphanum}`** | Recognizable + passes strength check. |
| Default password for students/staff | **Email (lowercased) if present, else admission/employee number** | No extra secret to distribute; admin sees it in the import report. |
| Guardian login fallback | **Phone number OR national ID + child's admission number** | Guardians who have neither email nor a set password can still authenticate. |

---

## 3. Architecture Overview

```
Platform Admin provisions school
    │
    ├── Platform Resend key → Welcome email to school admin
    │       (our cost, one-time per school)
    │
    └── School admin sets up their own credentials later
            │
            ├── TenantChannelConfig: emailEnabled, smsEnabled
            ├── TenantSecret: RESEND_API_KEY (email sends)
            ├── TenantSecret: AT_API_KEY + AT_USERNAME (SMS)
            └── (future) TenantSecret: MPESA_* (payments)

For every outbound send:
    1. Check TenantChannelConfig.emailEnabled (or smsEnabled)
    2. If disabled → skip silently, log at DEBUG
    3. If enabled → resolve TenantSecret for that service
    4. If secret missing → skip with WARN log, no exception thrown
    5. If secret present → create provider client, send
```

The email listener (`EmailNotificationListener`) is the only consumer. It does the channel+secret check before calling the provider. No changes to RabbitMQ topology.

---

## 4. New Entities

### 4.1 `TenantChannelConfig`

Table: `tenant_channel_configs`

| Column | Type | Notes |
|---|---|---|
| `tenant_id` | UUID (PK) | One row per school |
| `email_enabled` | BOOLEAN DEFAULT true | Platform-level toggle |
| `sms_enabled` | BOOLEAN DEFAULT false | Starts disabled |
| `email_from_name` | VARCHAR(100) | e.g. "St. Mary's Academy" — overrides the default from-name in sent emails |
| `email_reply_to` | VARCHAR(100) | Reply-to address, nullable |
| `created_at` | TIMESTAMP | Auditable |
| `updated_at` | TIMESTAMP | Auditable |

One row created automatically when a school is provisioned (defaults: email=true, sms=false). No foreign key to `schools` — same pattern as `SchoolProfile`.

### 4.2 `TenantSecret`

Table: `tenant_secrets`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `tenant_id` | UUID NOT NULL | |
| `secret_type` | VARCHAR(50) NOT NULL | Enum value — see below |
| `secret_value` | TEXT NOT NULL | Plaintext for now; Vault in SM7 |
| `description` | VARCHAR(255) | Human label, e.g. "Production Resend key" |
| `is_active` | BOOLEAN DEFAULT true | |
| `created_at` | TIMESTAMP | |
| `updated_at` | TIMESTAMP | |

Unique constraint: `(tenant_id, secret_type)` — one value per service per school.

`SecretType` enum values (start with these, extend without schema changes):

```
RESEND_API_KEY
AT_API_KEY
AT_USERNAME
MPESA_CONSUMER_KEY
MPESA_CONSUMER_SECRET
MPESA_PASSKEY
MPESA_SHORTCODE
```

---

## 5. New Enums

### 5.1 `SecretType`
Package: `secrets/enums/SecretType.java`
```java
public enum SecretType {
    RESEND_API_KEY,
    AT_API_KEY,
    AT_USERNAME,
    MPESA_CONSUMER_KEY,
    MPESA_CONSUMER_SECRET,
    MPESA_PASSKEY,
    MPESA_SHORTCODE
}
```

---

## 6. New DTOs

### 6.1 Request DTOs (`secrets/dto/request/`)

**`CreateSecretRequest`**
```
secretType (SecretType, required)
secretValue (String, required, max 500 chars)
description (String, optional)
```

**`UpdateSecretRequest`**
```
secretValue (String, required)
description (String, optional)
```

**`ChannelConfigUpdateRequest`**
```
emailEnabled (Boolean, optional — patch semantics)
smsEnabled (Boolean, optional)
emailFromName (String, optional, max 100)
emailReplyTo (String, optional, valid email format)
```

### 6.2 Response DTOs (`secrets/dto/response/`)

**`SecretResponse`**
```
id (UUID)
secretType (SecretType)
maskedValue (String) — last 4 chars visible, e.g. "res_****a3bx"
description (String)
isActive (boolean)
createdAt (LocalDateTime)
updatedAt (LocalDateTime)
```

**`ChannelConfigResponse`**
```
emailEnabled (boolean)
smsEnabled (boolean)
emailFromName (String)
emailReplyTo (String)
hasResendKey (boolean) — derived: does TenantSecret with RESEND_API_KEY exist?
hasAtKey (boolean)     — derived: does TenantSecret with AT_API_KEY exist?
updatedAt (LocalDateTime)
```

---

## 7. New Services

### 7.1 `TenantSecretService` + `TenantSecretServiceImpl`
Package: `secrets/service/`

Methods:
```
SecretResponse create(UUID tenantId, CreateSecretRequest request)
SecretResponse update(UUID tenantId, UUID secretId, UpdateSecretRequest request)
void delete(UUID tenantId, UUID secretId)
List<SecretResponse> listAll(UUID tenantId)
Optional<String> getRawValue(UUID tenantId, SecretType type)  // internal use only — returns plaintext
```

`getRawValue()` is the method called by the email/SMS pipeline. It is NOT exposed in any controller response. Masked values only go to the frontend.

### 7.2 `TenantChannelConfigService` + impl
Package: `secrets/service/` (same package, it's tightly related)

Methods:
```
ChannelConfigResponse getConfig(UUID tenantId)
ChannelConfigResponse updateConfig(UUID tenantId, ChannelConfigUpdateRequest request)
boolean isEmailEnabled(UUID tenantId)   // used by email pipeline
boolean isSmsEnabled(UUID tenantId)     // used by SMS pipeline
```

Cache with `@Cacheable(value = "channelConfig", key = "#tenantId")` and evict on update. TTL 5 minutes (same as subscription cache). Channel config rarely changes but is checked on every send.

### 7.3 `TenantResendFactory`
Package: `secrets/service/` or `messaging/service/`

```java
@Service
public class TenantResendFactory {

    // Returns a Resend client for the given tenant, or empty if not configured.
    public Optional<Resend> getClient(UUID tenantId) {
        return tenantSecretService.getRawValue(tenantId, SecretType.RESEND_API_KEY)
            .map(Resend::new);
    }

    // Returns the platform-level Resend client (always available in prod).
    public Resend getPlatformClient() { ... }
}
```

Cache per-tenant Resend instances in a `ConcurrentHashMap<UUID, Resend>` with a `@EventListener` that evicts when the secret is updated. Creating a Resend instance is cheap (stores API key + HTTP client), so on-demand creation is fine.

### 7.4 `OnboardingNotificationService`
Package: `school/service/` (lives close to the provisioning flow)

```
void sendAdminWelcomeEmail(SchoolOnboardResponse response)  // uses PLATFORM key
void sendPasswordResetConfirmation(UUID tenantId, String adminEmail, String schoolName, String portalUrl)
void sendGuardianWelcomeEmail(UUID tenantId, String guardianEmail, String guardianFirstName, String defaultPassword, String studentName, String portalUrl)
```

`sendAdminWelcomeEmail` always uses `TenantResendFactory.getPlatformClient()` — not the tenant's key.

`sendGuardianWelcomeEmail` checks:
1. `TenantChannelConfigService.isEmailEnabled(tenantId)` → skip if false
2. `TenantResendFactory.getClient(tenantId)` → skip if empty, log WARN
3. If present → send

All three methods publish to RabbitMQ (async via `EmailNotificationListener`). The channel+secret check happens inside the listener, not the publisher — so the check is always performed at send time, not at event publication time. This means if the school configures their key after the event was published, it still works.

---

## 8. Updated Email Pipeline

`EmailNotificationListener.onEmailNotification(EmailMessage)` gets two new pre-checks:

```
1. if (message.recipientType == ADMIN && message.templateType == WELCOME_ADMIN):
       use platform Resend client → skip tenant checks
   else:
       check TenantChannelConfigService.isEmailEnabled(tenantId) → if false, ack and return
       get TenantResendFactory.getClient(tenantId) → if empty, log WARN, ack and return
       use tenant client
2. resolve from-name from TenantChannelConfig.emailFromName (fallback: platform default)
3. send via ResendEmailServiceImpl
```

No other changes to the listener. The rest of the pipeline (idempotency, DLQ, retry) is unchanged.

---

## 9. New Email Templates

All under `src/main/resources/templates/emails/`.

### 9.1 `welcome-admin.html`
Subject: `"Welcome to Psyllabus — Set Your Password"`
Variables: `toName`, `schoolName`, `tempPassword`, `portalUrl`, `supportEmail`
Content:
- Greeting: "Hi {toName}, welcome to {schoolName} on Psyllabus."
- Your temporary password is: `[highlighted box: tempPassword]`
- Login at: `[button: portalUrl]`
- "Enter this password on the login page. You'll be asked to set a new password immediately."
- Support email in footer.

### 9.2 `welcome-admin-confirmation.html`
Subject: `"Your Psyllabus password has been set"`
Variables: `toName`, `schoolName`, `loginUrl`, `supportEmail`
Content:
- "Your password has been set successfully."
- "Log in to your school dashboard: [button: loginUrl]"
- What to do next (3 bullet points): set school profile, configure email settings, invite staff.

### 9.3 `guardian-welcome.html`
Subject: `"You've been added as a guardian on Psyllabus"`
Variables: `toName`, `studentName`, `defaultPassword`, `portalUrl`, `supportEmail`
Content:
- "Hi {toName}, you've been added as a guardian for {studentName} on Psyllabus."
- "Your default password is: `[defaultPassword]`"
- "Your username is your email address."
- Login at: `[button: portalUrl]`
- "You can change your password after logging in."

Add to `EmailTemplateType` enum:
```java
WELCOME_ADMIN("welcome-admin"),
WELCOME_ADMIN_CONFIRMATION("welcome-admin-confirmation"),
GUARDIAN_WELCOME("guardian-welcome");
```

Add subject cases to `ResendEmailServiceImpl.subjectFor()`.

---

## 10. New API Endpoints

### 10.1 Platform Admin — Cross-tenant secrets
Base: `/api/platform/schools/{schoolId}/secrets`
Auth: `@PreAuthorize("hasRole('PLATFORM_ADMIN')")`

| Method | Path | Description |
|---|---|---|
| GET | `/` | List all secrets (masked values) for a school |
| POST | `/` | Create a new secret |
| GET | `/{id}` | Get one secret (masked) |
| PUT | `/{id}` | Update value |
| DELETE | `/{id}` | Delete |

Base: `/api/platform/schools/{schoolId}/channel-config`
Auth: `@PreAuthorize("hasRole('PLATFORM_ADMIN')")`

| Method | Path | Description |
|---|---|---|
| GET | `/` | Get channel config for a school |
| PATCH | `/` | Update email/SMS toggles, from-name, reply-to |

### 10.2 School Admin — Own secrets
Base: `/api/schools/me/secrets`
Auth: `@PreAuthorize("hasRole('ADMIN')")`, tenant from `TenantContext`

| Method | Path | Description |
|---|---|---|
| GET | `/` | List own secrets (masked) |
| POST | `/` | Create a new secret |
| GET | `/{id}` | Get one (masked) |
| PUT | `/{id}` | Update value |
| DELETE | `/{id}` | Delete |

Base: `/api/schools/me/channel-config`
Auth: `@PreAuthorize("hasRole('ADMIN')")`

| Method | Path | Description |
|---|---|---|
| GET | `/` | Get own channel config |
| PATCH | `/` | Toggle email/SMS, set from-name |

Note: These endpoints live in a new `SchoolSecretController` and `SchoolChannelConfigController`. Both extend `BaseController`.

---

## 11. First-Time Login Flows

### 11.1 School Admin
- Platform admin provisions school → welcome email sent via **platform Resend key**
- Email contains: `tempPassword = "Welcome-{sanitizedSchoolName}-{8 random alphanum}"`
  - Example: `"Welcome-StMarysAcademy-8kM2xPq3"`
  - Sanitize: strip everything except `[a-zA-Z0-9]` from the school name
  - This passes `isPasswordStrong()` (uppercase W, 8+ chars, digit in random part — generate until digit present if needed)
- Admin logs in with email + temp password → `mustChangePassword=true` detected → force-reset flow
- After reset: confirmation email sent via platform Resend key
- `mustChangePassword` set to `false`

Password generation helper (add to `RandomUtils` or a private method in `SchoolServiceImpl`):
```java
private String generateAdminTempPassword(String schoolName) {
    String sanitized = schoolName.replaceAll("[^a-zA-Z0-9]", "");
    if (sanitized.length() > 12) sanitized = sanitized.substring(0, 12);
    String random = RandomUtils.generateRandomAlphanumeric(8); // ensure at least one digit
    return "Welcome-" + sanitized + "-" + random;
}
```

### 11.2 Staff (imported via CSV)
- `mustChangePassword = true` — force reset on first login. Default creds are guessable (email or employee number), so a reset is required.
- **Default username:** `employeeNumber` (e.g. `EMP-0001`)
- **Default password:** email (lowercased) if present, otherwise `employeeNumber`
- How they learn their creds: import completion report (SM4.11) shows the generated employee number per row; school admin distributes
- No welcome email by default (muted onboarding policy — too many users, school admin handles distribution)
- First login: enter default creds → `mustChangePassword=true` detected → `changeToken` in Redis → reset form → new password → full session

### 11.3 Students (imported via CSV)
- `mustChangePassword = true` — same rationale as staff. Admission number is semi-public within the school.
- **Default username:** `admissionNumber`
- **Default password:** email (lowercased) if present, otherwise `admissionNumber`
- How they learn their creds: completion report + school admin communicates via class teacher
- No welcome email by default
- First login: identical to staff flow above

### 11.4 Guardians
Two sub-cases:

**Guardian has email (majority)**
- `mustChangePassword = true` — email-as-password is guessable
- **Default username:** email (lowercased)
- **Default password:** email (lowercased) — same as username
- Welcome email sent IF:
  - `TenantChannelConfig.emailEnabled == true`
  - School has `RESEND_API_KEY` configured in `TenantSecret`
  - Guardian email is not blank
- If either condition fails → no email, guardian uses default credentials communicated by school admin out-of-band
- First login: enter email + email-as-password → force reset → new password set

**Guardian without email (edge case)**
- `mustChangePassword = true`
- **Default username:** phone number (normalized: strip spaces, keep country code)
- **Default password:** phone number (same as username)
- Login endpoint accepts phone number as the identifier — see JPQL update below
- No email sent — nothing to send to
- School admin must communicate creds verbally or via SMS (if AT configured)

> **Important:** Add `phone` to the identifier lookup in `UserRepository.findByIdentifierAndTenantId` so guardians can also log in with their phone number:
```sql
WHERE u.tenantId = :tenantId
AND (u.username = :identifier OR u.email = :identifier OR u.phone = :identifier)
```

### 11.5 What happens with no Resend key configured
- Channel check fails silently → no email sent → no exception → user logs in with default password
- Dashboard shows a "Email not configured" badge in school settings (frontend reads `ChannelConfigResponse.hasResendKey`)
- School admin can self-serve by adding their own Resend API key under `/api/schools/me/secrets`
- Platform admin can also set it for them under `/api/platform/schools/{schoolId}/secrets`

---

## 12. application.yml Additions

```yaml
platform:
  email:
    # Used only for: school admin welcome email + confirmation email
    # All other sends use the school's own Resend API key
    admin-onboarding-enabled: true
    from-name: "Psyllabus Team"
    from-address: ${RESEND_FROM:noreply@psyllabus.co.ke}

channel:
  defaults:
    email-enabled: true    # default for new schools
    sms-enabled: false     # default for new schools
```

No changes to `application-prod.yml` beyond ensuring `RESEND_API_KEY` is set as env var (already there).

---

## 13. SchoolOnboardResponse — New Field

Add `adminFirstName` to populate the `toName` greeting in the welcome email:

```java
public record SchoolOnboardResponse(
    UUID schoolId,
    String schoolName,
    String subdomainPrefix,
    String adminEmail,
    String adminFirstName,   // ← new
    String adminTempPassword,
    String portalLoginUrl,
    PlanType planType,
    LocalDateTime provisionedAt,
    UUID provisionedByAdmin
) {}
```

`SchoolServiceImpl.onboardSchool()` already has `request.adminFirstName()` — populate the new field there.

---

## 14. Where to Wire the Email Send

Do NOT call `onboardingNotificationService.sendAdminWelcomeEmail()` inside `@Transactional` methods. If the transaction rolls back after the message is published to RabbitMQ, the email still goes out (orphaned send).

**Correct pattern:** call it from the controller after the service returns.

In `PlatformAdminController.provisionSchool()`:
```java
SchoolOnboardResponse response = platformAdminService.provisionSchool(request);
onboardingNotificationService.sendAdminWelcomeEmail(response);  // outside transaction
return ResponseEntity.status(201).body(ApiResponse.success(response, "School provisioned"));
```

Inject `OnboardingNotificationService` into the controller. This is fine — the controller delegates to a service that publishes to RabbitMQ; no business logic lives in the controller.

For the confirmation email after password reset: call from `AuthServiceImpl.completePasswordReset()` — this is already outside the main session transaction and can safely fire the RabbitMQ publish at the end of the method.

---

## 15. Milestones

### SM4.14 — Tenant Secrets & Channel Config (prerequisite to SM5.18)

- [ ] **4.14.1** — `TenantSecret` entity + repository (`secrets/entities/`, `secrets/repository/`)
- [ ] **4.14.2** — `SecretType` enum (`secrets/enums/`)
- [ ] **4.14.3** — `TenantChannelConfig` entity + repository
- [ ] **4.14.4** — `TenantSecretService` + impl (CRUD, `getRawValue()` internal method, masking)
- [ ] **4.14.5** — `TenantChannelConfigService` + impl (toggle flags, `@Cacheable`)
- [ ] **4.14.6** — Request + response DTOs
- [ ] **4.14.7** — `TenantResendFactory` — per-tenant Resend client with in-memory cache
- [ ] **4.14.8** — Update `EmailNotificationListener` — channel check + secret resolution before every send
- [ ] **4.14.9** — Platform admin controller: `/api/platform/schools/{schoolId}/secrets` + `/channel-config`
- [ ] **4.14.10** — School admin controller: `/api/schools/me/secrets` + `/channel-config`
- [ ] **4.14.11** — Auto-create `TenantChannelConfig` row on school provisioning (in `SchoolServiceImpl.onboardSchool()`)
- [ ] **4.14.12** — `./mvnw compile -q` passes

### SM5.18 — Onboarding Email & First-Time Login Flow (depends on SM4.14)

- [ ] **5.18.1** — `generateAdminTempPassword(schoolName)` helper in `SchoolServiceImpl`; replace `RandomUtils.generateRandomAlphanumeric(12)`
- [ ] **5.18.2** — Add `adminFirstName` to `SchoolOnboardResponse`
- [ ] **5.18.3** — `OnboardingNotificationService` (`sendAdminWelcomeEmail`, `sendPasswordResetConfirmation`, `sendGuardianWelcomeEmail`)
- [ ] **5.18.4** — Wire `sendAdminWelcomeEmail()` into `PlatformAdminController.provisionSchool()` (outside transaction)
- [ ] **5.18.5** — Wire `sendPasswordResetConfirmation()` into `AuthServiceImpl.completePasswordReset()` (at end of method)
- [ ] **5.18.6** — `EmailTemplateType` enum: add `WELCOME_ADMIN`, `WELCOME_ADMIN_CONFIRMATION`, `GUARDIAN_WELCOME`
- [ ] **5.18.7** — Add subject cases for new types in `ResendEmailServiceImpl.subjectFor()`
- [ ] **5.18.8** — Create `templates/emails/welcome-admin.html` (Thymeleaf)
- [ ] **5.18.9** — Create `templates/emails/welcome-admin-confirmation.html` (Thymeleaf)
- [ ] **5.18.10** — Create `templates/emails/guardian-welcome.html` (Thymeleaf)
- [ ] **5.18.11** — Guardian welcome email trigger in `OnboardingBatchServiceImpl.createStudentAndGuardiansFromRow()` — publish after guardian is created, only if email present
- [ ] **5.18.12** — Default password logic for staff import: `email.toLowerCase()` if present, else `employeeNumber` — wire into `OnboardingBatchServiceImpl.createStaffFromRow()`
- [ ] **5.18.13** — Default password logic for student import: `email.toLowerCase()` if present, else `admissionNumber` — wire into `createStudentAndGuardiansFromRow()`
- [ ] **5.18.14** — Default password for guardian: `email.toLowerCase()` if email present, else `phone` (used as both username and password)
- [ ] **5.18.15** — Update `UserRepository.findByIdentifierAndTenantId` JPQL to also match `u.phone = :identifier`
- [ ] **5.18.16** — Update `DevDataSeeder` to use `email.toLowerCase()` as default password for all seeded users except the platform admin and school admin; print in startup banner
- [ ] **5.18.17** — `./mvnw compile -q` passes; manual smoke test: provision school → email received → login with temp password → force reset → confirmation email

---

## 16. Out of Scope (this spec)

- SMS welcome flow (Africa's Talking) — add `AT_API_KEY` to secrets now, implement sends in SM6
- MPESA — fields defined in `SecretType` enum, no logic yet
- Vault/encryption for secrets — SM7
- Self-serve guardian registration — not in scope; guardians are always created by bulk import or admin
- Forgot-password for admin — reuse the existing force-reset flow; a "resend welcome email" endpoint can be added by platform admin in a later sprint
