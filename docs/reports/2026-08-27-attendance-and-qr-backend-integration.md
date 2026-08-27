# Phase Report — Attendance & QR Check-In Backend Integration

**Date:** 2026-08-27

## Summary

Implemented the real Attendance & QR Check-In backend domain (`attendance` and
`qr_check_in_tokens` tables, entities, DTOs, exceptions, services, controllers) and
replaced every remaining mocked attendance/check-in flow in the frontend with real
Spring Boot APIs. Closed the `getParticipationById` seam the Participation phase
deliberately left open — organizer manual check-in now resolves and authorizes a real
participation entirely server-side, with no generic "look up any participation by id"
endpoint. Extended `OrganizerDemotionServiceImpl`'s cascade to delete attendance/QR
rows for a demoted organizer's own actions. Reports and Admin Activity remain mocked,
untouched, as scoped.

## Source Documents Reviewed

All 25 documents listed in the task brief were read in full (architecture docs,
discovery docs, all six prior phase reports, `claude.md`) before any code was
written — architecture-decisions.md (ADR-6 QR token design, ADR-11 check-in window),
database-schema.md, domain-model-and-state-machines.md, rest-api-design.md,
dto-catalogue.md, security-and-authentication.md, transactions-and-integrity.md,
error-contract.md, business-rules.md, routes-and-authorization.md,
risks-and-open-decisions.md, frontend-backend-replacement-map.md,
frontend-mock-inventory.md, domain-models.md, service-contracts.md, and the existing
`api-participation.md`/`api-actions.md`.

## Participation Seam Closed

`getParticipationById(participationId)` — the frontend's temporary stub that always
returned `null` — is deleted entirely from `participation.service.js`. It is **not**
replaced with a real equivalent of the same shape. Instead, `POST
/attendance/check-in/manual` accepts a `participationId` directly and resolves it
entirely server-side: `ParticipationRepository.findById` (a plain JPA primary-key
lookup, no new query needed), then an ownership check comparing the participation's
action's `organizationId` against the authenticated organizer's own organization —
mismatch or nonexistent id both return 404 (`attendance.participationNotFound` /
`attendance.notOwner`), never disclosing which. No generic "get any participation by
id" endpoint was added, per the task brief's explicit prohibition.

## Database and Flyway Changes

New migration: `V5__attendance_and_qr_schema.sql` — creates `attendance` and
`qr_check_in_tokens`. V1–V4 untouched. Full column/constraint list, deviations from
the originally-sketched FK policy (`ON DELETE RESTRICT` instead of `SET NULL` on
`recorded_by_organizer_id` — MySQL 8 refuses `SET NULL`/`SET DEFAULT` as a referential
action on a column also referenced by a `CHECK` constraint), and index list are all
documented in full in `docs/backend-discovery/api-attendance-and-qr.md` § Table /
schema — not repeated here.

Both tables use `CHAR(36)` UUIDs, `DATETIME(6)` UTC timestamps, `InnoDB`/`utf8mb4`/
`utf8mb4_0900_ai_ci`, and `VARCHAR + CHECK` enums, matching every prior migration's
conventions exactly. Verified empirically against a real local MySQL 8.0.46 instance
(the migration failed once during development on the `SET NULL`/`CHECK` conflict,
fixed, then applied cleanly).

## Entities and Enums Created

`Attendance`, `QrCheckInToken` (entities); `AttendanceStatus` (`CHECKED_IN`,
`CHECKED_OUT`), `CheckInMethod` (`QR`, `MANUAL`) — both `@Enumerated(STRING)`,
matching every other enum in this codebase. No `MODERATOR`-adjacent or otherwise
excluded role/state was introduced anywhere.

## QR Security Model

Signed HS256 JWT (`QrTokenService`, reusing the existing `TokenSigner`/
`Hs256TokenSigner` the access token already uses — no new signing infrastructure).
Claims: `actionId`, `organizerId`, `jti`, plus standard `iat`/`exp`. No participant
PII, no access/refresh token material. TTL: 10 minutes
(`QrTokenService.QR_TOKEN_TTL_MINUTES`).

Validation order (identical for `checkInByQr` and `validateToken`): signature/expiry
→ decoded `jti` must equal the action's current `qr_check_in_tokens.token_id` (makes
regeneration invalidate the previous token even before it expires) → decoded
`organizerId` must equal the action's real owning organizer. All three failure modes
collapse to `attendance.invalidToken` except a genuinely expired-but-valid signature,
which returns the distinct `attendance.expiredToken` (`QrTokenService.parse`
inspects the underlying `ExpiredJwtException` cause to make this distinction — the
existing `Hs256TokenSigner.verify()` otherwise collapses both into one generic
`InvalidTokenException`).

The raw signed JWT is never persisted anywhere — only `qr_check_in_tokens.token_id`
(the `jti`) is stored, never logged. This is a deliberate deviation, documented in
full in the API doc: it means `GET /organizer/actions/{id}/qr-token` can never
reconstruct a previously-issued token and always 404s (`attendance.qrSessionNotFound`)
once ownership passes — nothing to leak from a database dump, and the frontend
already treats that 404 as "no active session, generate a fresh one," which is
always safe (regeneration always supersedes).

## Backend Endpoints Implemented

| Method | Path | Roles |
|---|---|---|
| `POST` | `/organizer/actions/{actionId}/qr-token` | `ORGANIZER` (owner) |
| `GET` | `/organizer/actions/{actionId}/qr-token` | `ORGANIZER` (owner) |
| `GET` | `/organizer/actions/{actionId}/attendance` | `ORGANIZER` (owner) |
| `POST` | `/attendance/check-in/qr` | `VOLUNTEER` |
| `POST` | `/attendance/check-in/manual` | `ORGANIZER` (owner of the participation's action) |
| `POST` | `/attendance/{attendanceId}/check-out` | `ORGANIZER` (owner) |
| `POST` | `/attendance/validate-token` | any authenticated |
| `GET` | `/attendance/me` | any authenticated |

Two controllers, mirroring the existing audience-split pattern:
`OrganizerAttendanceController` (`/organizer/actions/**`, class-level
`@PreAuthorize("hasRole('ORGANIZER')")`, mirrors `OrganizerParticipantsController`)
and `AttendanceController` (`/attendance/**`, mixed roles, method-level
`@PreAuthorize`, mirrors `ParticipationController`).

## QR Token Lifecycle

Generate/regenerate (`POST /organizer/actions/{id}/qr-token`) always supersedes any
previous session — a fresh `jti` is minted and the single `qr_check_in_tokens` row
for that action is upserted (find-or-create, then set fields, then save — never a
history table). No window check on generation (an organizer may prepare a code
before the window opens); action check-in eligibility (see below) is still enforced.

## Check-In Lifecycle

`NOT_CHECKED_IN → CHECKED_IN → CHECKED_OUT` (terminal, no re-entry). Shared,
method-invariant eligibility rule (`AttendanceEligibility.requireCheckInEligible`):
action lifecycle not `DRAFT`/`CANCELLED`, moderation `APPROVED`, organization
`APPROVED` — deliberately the same **visibility**-level policy `v_public_actions`
uses (`PUBLISHED` **or** `CLOSED`), broader than the narrower join-eligibility rule,
so a volunteer who joined while `PUBLISHED` can still check in after the organizer
later moves the action to `CLOSED`. This resolves a genuine ambiguity the
architecture docs left open ("published & visible," without spelling out which of
the two existing policies that phrase meant) — documented explicitly, not guessed
silently, in `api-attendance-and-qr.md` § Action check-in eligibility.

## Check-In Window

`AttendanceEligibility.requireWithinCheckInWindow` — opens 30 minutes before
`Action.startAt`, closes 180 minutes after it, computed as plain `Instant`
arithmetic (`startAt` is already an absolute UTC instant on the entity; the action's
`timezone` column is display-only and never enters this comparison — no DST/zone
ambiguity possible). **QR self-check-in only** (ADR-11) — never enforced for manual
check-in (organizer discretion is the entire reason manual check-in exists) or for
QR session generation/regeneration.

## Volunteer Check-In

No bespoke "volunteer generates a QR" endpoint was added — inspecting the
pre-existing frontend confirmed the product direction is inverted from a typical
badge-scan flow: the **organizer** generates/displays one QR code per action
(`OrganizerCheckInView.vue`, using the already-present `qrcode` package) and
**volunteers scan it** with their own camera (`CheckInView.vue`, using the
already-present `vue-qrcode-reader` package). This existing UI direction was
preserved exactly; no new QR rendering package was installed.

## Organizer Scanning

`POST /attendance/check-in/qr` — validates the token (see § QR security model),
checks action eligibility and the check-in window, resolves the scanning volunteer's
own `CONFIRMED` participation (from their bearer token, never the QR payload — the
token only ever identifies an action + organizer), locks that participation row, and
inserts the attendance row. `actionId` inside the payload is never trusted on its own
— every check re-derives from the real `Action`/`Organization` rows it points to.

## Manual Check-In

`POST /attendance/check-in/manual` — resolves/authorizes the participation (see §
Participation Seam Closed), requires `CONFIRMED` status, checks action eligibility
(no window check), locks the participation row, inserts the attendance row with
`recordedByOrganizerId` set to the caller. A different organizer attempting the same
`participationId` gets 404 `attendance.notOwner`.

## Duplicate Check-In Protection

Two independent layers, matching the Participation phase's capacity-locking pattern
exactly: (1) `ParticipationRepository.findByIdForUpdate` (`SELECT ... FOR UPDATE`)
held for the entire "no existing attendance row → insert" sequence, for both QR and
manual paths; (2) `UNIQUE (participation_id)` on `attendance`, a
`DataIntegrityViolationException` caught and rethrown as
`attendance.alreadyCheckedIn`. Verified with a real two-thread
`ExecutorService`/`CountDownLatch` concurrency integration test: exactly one `201`,
the other `409`, exactly one `attendance` row in the database afterward.

## My Actions Attendance

`MyActionResponse` gained a new `attendance: AttendanceResponse | null` field.
`ParticipationServiceImpl.myActions()` batch-fetches attendance for the page's
participation ids in one extra query (`AttendanceRepository.findByParticipationIdIn`)
— never a per-row query. `recordedByOrganizerId` is always `null` on this
self-view (`AttendanceMapper.toResponse(attendance, includeRecordedBy=false)`).

## Organizer Participant Attendance

`OrganizerParticipantResponse` gained the same `attendance` field, batch-fetched
identically in `OrganizerParticipantServiceImpl.list()`, with
`recordedByOrganizerId` populated (`includeRecordedBy=true`) since this is the
owning organizer's own view.

## Organizer Demotion Cascade

`OrganizerDemotionServiceImpl.demote()` gained the next explicit cascade step:
`attendanceRepository.deleteByActionIdIn(actionIds)` and
`qrCheckInTokenRepository.deleteByActionIdIn(actionIds)`, for the demoted
organization's own action ids, inside the same transaction as every other cascade
step. `qr_check_in_tokens` does not reference `participations` at all, so this call
is load-bearing (not just defensive) for cleaning it up. Verified an unrelated
volunteer's attendance in a different organization's action survives untouched, both
in a unit test (mocked repositories, exact action-id list asserted) and a real-MySQL
integration test, and via a live curl walkthrough against the running dev backend.

**Ordering bug found and fixed during testing** (see § Bugs Found below): the
attendance/QR-token deletes must run **before** the participation delete, not after.

## Backend Files Created

- `attendance/entity/{Attendance,AttendanceStatus,CheckInMethod,QrCheckInToken}.java`
- `attendance/repository/{AttendanceRepository,QrCheckInTokenRepository}.java`
- `attendance/dto/{AttendanceResponse,QrSessionResponse,QrCheckInRequest,ManualCheckInRequest,QrTokenValidationResponse}.java`
- `attendance/mapper/AttendanceMapper.java`
- `attendance/exception/{AttendanceInvalidRequestException,AttendanceNotOwnerException,AttendanceParticipationNotFoundException,AttendanceNotConfirmedException,AttendanceActionNotJoinableException,AttendanceAlreadyCheckedInException,AttendanceNotCheckedInException,AttendanceInvalidTokenException,AttendanceExpiredTokenException,AttendanceOutsideCheckInWindowException,AttendanceQrSessionNotFoundException}.java`
- `attendance/service/{AttendanceService,QrTokenService}.java`
- `attendance/service/impl/{AttendanceServiceImpl,AttendanceEligibility}.java`
- `attendance/controller/{AttendanceController,OrganizerAttendanceController}.java`
- `src/main/resources/db/migration/V5__attendance_and_qr_schema.sql`
- `attendance/service/impl/AttendanceServiceImplTest.java`,
  `attendance/service/QrTokenServiceTest.java`,
  `attendance/controller/AttendanceIntegrationTest.java` (tests)

## Backend Files Modified

- `organizations/service/impl/OrganizerDemotionServiceImpl.java` — attendance/QR
  cascade step added (and its ordering bug fixed — see § Bugs Found)
- `participation/dto/MyActionResponse.java`,
  `participation/dto/OrganizerParticipantResponse.java` — `attendance` field added
- `participation/service/impl/ParticipationServiceImpl.java`,
  `participation/service/impl/OrganizerParticipantServiceImpl.java` — batch
  attendance fetch wired in
- `participation/repository/ParticipationRepository.java` — added
  `findByIdForUpdate` (locked lookup by participation id, needed for the check-in
  transaction)
- `organizations/service/impl/OrganizerDemotionServiceImplTest.java`,
  `participation/service/impl/ParticipationServiceImplTest.java` — updated
  constructor calls, new cascade assertions added

## Frontend Files Created

- `services/normalizeApiAttendance.js`

## Frontend Files Modified

- `features/attendance/services/attendance.service.js` — fully rewritten against
  the real backend (`httpClient`), replacing every mock/localStorage call
- `features/attendance/stores/attendance.store.js` — unchanged in shape;
  `validateToken(token, lang)` gained an optional locale parameter
- `features/attendance/utils/attendanceErrors.js` — added `OUTSIDE_CHECK_IN_WINDOW`
- `features/attendance/views/CheckInView.vue` — `resolvedAction`/`resolvedActionTitle`
  adapted to the normalized `ActionSummaryResponse` shape (localized string title,
  not the mock's raw bilingual object); passes `locale.value` into `validateToken`
- `features/participation/services/participation.service.js` —
  `getParticipationById` stub removed entirely
- `locales/el/attendance.js`, `locales/en/attendance.js` — added
  `errors.outsideCheckInWindow` translations

`OrganizerCheckInView.vue`, `OrganizerParticipantsView.vue`, `MyActionsView.vue`,
`MyActionCard.vue` needed **no changes** — all already consumed
`attendanceStore`'s existing state/actions, which are now backed by real data
transparently.

## Mock Files Retained

- `features/actions/utils/actionVisibility.js`,
  `features/actions/mocks/actions.mock.js`,
  `features/organizer/mocks/organizerActions.storage.js` — no longer imported by
  `attendance.service.js` (now fully real), but still load-bearing for
  still-mocked Admin/Reports domains (`admin/mocks/actionModeration.storage.js`,
  `admin/mocks/organizations.storage.js`, `admin/mocks/organizations.mock.js`,
  `admin/services/reports.service.js`)
- `features/attendance/utils/checkInWindow.js` — retained, now a UI-only advisory
  on the organizer's QR screen alongside (not instead of) the backend's own hard
  window enforcement
- All Admin Activity / Reports mocks — untouched

## Mock Files Removed

- `features/attendance/mocks/attendance.storage.js`
- `features/attendance/mocks/qrSession.storage.js`
- `features/attendance/utils/qrToken.js` (the unsigned base64url mock token)

## Mixed Mock/API Boundary

Attendance & QR check-in, Participation, Actions, Organizations, and Authentication
are all real now. Reports and Admin Activity remain entirely mocked — no
`admin_activity_log` persistence was introduced this phase, even though the
architecture docs sketched an `ATTENDANCE_MANUAL_RECORDED` activity-log entry for
manual check-in; that logging call is deliberately deferred to the future
Reports/Admin-Activity phase, which owns that table exclusively (the task brief's
own explicit constraint: "Do NOT implement: ... Admin Activity persistence").

## Security Verification

- Every mutating endpoint re-derives the caller from `CurrentUserProvider` —
  `userId`/`organizerId` are never client-supplied request fields anywhere in the
  new DTOs.
- Ownership never comes from a client-supplied id alone — `participationId`,
  `attendanceId`, `actionId` are always re-verified against the authenticated
  organizer's own organization.
- 404, never 403, for "exists but not yours" (`attendance.notOwner`,
  `attendance.participationNotFound`), consistent with the rest of the codebase.
- No access token, refresh token, or participant PII in any QR payload — only
  `actionId`/`organizerId`/`jti`.
- The raw signed QR JWT is never logged and never persisted to the database.
- No `MODERATOR` role, no new role, anywhere.
- Verified live via curl: unauthenticated requests get 401; a foreign organizer's
  manual check-in/check-out attempts get 404 `attendance.notOwner`; a cancelled
  participation cannot check in (`attendance.notConfirmed`); regenerating a QR
  session invalidates the previous token (`attendance.invalidToken` on reuse).

## Backend Build and Tests

```
cd backend
set -a && source .env && set +a
./mvnw clean verify
```

**Result: `BUILD SUCCESS`, `Tests run: 279, Failures: 0, Errors: 0, Skipped: 0`**,
run against the proper isolated `onehelp_test` schema (created during this phase —
it did not exist before, and the `onehelp` MySQL user's grants were extended to
include it, mirroring exactly how `onehelp` itself was originally provisioned).

Every pre-existing test class remains green (Authentication, Users & Roles,
Organizations, Actions, Participation — no `MODERATOR` regression, confirmed by the
unchanged `UserRoleTest`), plus the new/extended attendance suite: 34 unit tests on
`AttendanceServiceImpl`, 6 on `QrTokenService`, 22 real-MySQL integration tests on
the full attendance/QR HTTP surface (including the concurrency and demotion-cascade
tests), and 2 new unit tests extending `OrganizerDemotionServiceImplTest`.

## Frontend Lint and Build

```
cd frontend
npm run lint    # clean, no errors
npm run build   # ✓ built in 5.06s, no errors
```

No Vitest was used, per the task brief.

## Manual End-to-End Verification

Backend, frontend, and MySQL all run locally together (verified `curl
http://localhost:8080/actuator/health` → 200, `curl http://localhost:5173/` → 200).

A full curl-driven walkthrough was run against the live dev backend, covering:
register → organizer application → admin approval → publish + moderate an action →
two volunteers join → organizer generates a QR session → volunteer validates the
token (no check-in) → volunteer checks in via QR (201) → the same volunteer scans
the same token again (409 `attendance.alreadyCheckedIn`) → organizer regenerates the
session, the old token is retried and rejected (401 `attendance.invalidToken`,
proving regeneration invalidates the previous token) → `GET
/organizer/actions/{id}/qr-token` returns 404 `attendance.qrSessionNotFound` right
after a successful generate (confirmed intentional, not a bug) → organizer manually
checks in the second volunteer (201) → a *different* organizer's manual check-in
attempt on the same participation is rejected (404 `attendance.notOwner`) →
check-out (200) → checking out again is rejected (409 `attendance.notCheckedIn`) →
`GET /attendance/me` and `GET /participations/me` both correctly show the checked-in
volunteer's real attendance embedded → `GET /organizer/actions/{id}/participants`
embeds both participants' real attendance → `GET
/organizer/actions/{id}/attendance` lists both records → a volunteer with a
*cancelled* participation is rejected from QR check-in (409
`attendance.notConfirmed`) → unauthenticated `GET /attendance/me` returns 401 →
demoting the organizer returns `200` with the correct `actionsRemoved` count, and
`attendance`/`qr_check_in_tokens` rows for that organization's actions are
confirmed gone from MySQL directly afterward.

**Browser UI walkthrough**: not performed this phase. The browser session available
in this environment was already authenticated as the project owner's own live admin
account; logging it out to drive a test organizer/volunteer flow through the UI
would have disrupted a real, already-active session, so it was deliberately skipped
rather than risked. This is the same documented trade-off prior phase reports have
made when direct browser access wasn't safely available — substituting a thorough
curl/HTTP walkthrough (above) rather than silently upgrading confidence. The
frontend code paths themselves (`CheckInView.vue`, `OrganizerCheckInView.vue`,
`attendance.store.js`) were read and reasoned through carefully against the real
API's exact response shapes, and `npm run build` compiling cleanly confirms no
import/reference errors in the modified Vue components.

## MySQL Verification

```sql
SELECT id, participation_id, action_id, user_id, status, checked_in_at, check_in_method, recorded_by_organizer_id
FROM attendance WHERE action_id = 'ACTION_ID';
-- 2 rows: one QR/CHECKED_IN, one MANUAL/CHECKED_OUT, as expected from the walkthrough above

SELECT action_id, token_id, issued_at, expires_at, issued_by_organizer_id FROM qr_check_in_tokens;
-- one row per action with an active/regenerated session

-- After demoting the organizer:
SELECT COUNT(*) FROM attendance WHERE action_id IN ('ACTION_ID','ACTION2_ID');       -- 0
SELECT COUNT(*) FROM qr_check_in_tokens WHERE action_id IN ('ACTION_ID','ACTION2_ID'); -- 0
```

## Bugs Found

**`OrganizerDemotionServiceImpl` cascade ordering** (found by the test-writing pass,
confirmed independently by the manual curl walkthrough above before the fix was
picked up by a backend restart): the original cascade order deleted `participations`
before `attendance`/`qr_check_in_tokens`. Since every `deleteByActionIdIn` call here
is a Spring Data derived delete (a queued `remove()` per matched entity, not a bulk
`DELETE`) and the whole method flushes as one batch at commit, deleting
participations first let MySQL's own `attendance.participation_id ON DELETE CASCADE`
silently remove the same attendance rows as a side effect first; Hibernate's own
still-queued, version-checked attendance delete then matched zero rows and threw a
spurious `OptimisticLockingFailureException`, surfacing as `409 common.staleWrite` on
`POST /admin/organizations/{id}/demote` whenever the demoted organizer had any
attendance history at all. Reproduced live (curl walkthrough returned `409
common.staleWrite` against the pre-fix build) and via a dedicated integration test.

## Fixes Applied

Reordered `OrganizerDemotionServiceImpl.demote()`'s cascade: `attendance` and
`qr_check_in_tokens` are now deleted **before** `participations`, not after — the
logically-correct "children before parents" order, and the one that avoids the
flush-ordering race described above. Verified: the same curl walkthrough that
previously returned `409` now returns `200` with the correct `actionsRemoved` count
and both tables confirmed empty for the demoted organization's actions.

## Remaining TODO

- `GET /organizer/actions/{id}/qr-token` always 404s by design (raw tokens are
  never persisted) — a documented, deliberate limitation, not a gap to close later
  unless a future requirement needs the endpoint to carry more information.
- Action check-in eligibility's "published & visible" reading (broader than
  join-eligibility) resolves a genuine architecture-doc ambiguity using the
  narrowest textually-supported interpretation — revisit if a future ADR resolves
  this explicitly.
- Action cancellation's effect on existing attendance remains unresolved,
  deliberately, matching the same open item Participation already left (item 21,
  risks-and-open-decisions.md).
- No admin attendance-management UI/endpoints, bulk editing, exports, or
  certificates — all permanently excluded.
- Browser UI walkthrough substituted with curl/HTTP verification this phase (see §
  Manual End-to-End Verification) — worth a real browser pass in an environment
  without an already-live admin session next time.

## Suggested Next Feature

OneHelp Reports Backend & Final Mock Removal — Volunteer Reports, Admin Review,
Real Domain Linking, Remaining Compatibility Cleanup & Incremental Frontend
Integration
