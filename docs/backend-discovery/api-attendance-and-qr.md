# API Discovery — Attendance & QR Check-In

Status: implemented against the real backend (MySQL-backed). Replaces
`features/attendance/services/attendance.service.js`'s mock, `onehelp.attendance`
and `onehelp.attendance.qrSession` localStorage, and the unsigned base64url mock QR
token entirely. Closes the `getParticipationById` seam left open by
`docs/backend-discovery/api-participation.md`.

## Domain overview

`Attendance` records a volunteer's actual presence at an `Action` — distinct from
`Participation`, which only records who joined. Participation remains the source of
truth for who joined and whether that registration is still confirmed; Attendance
becomes the source of truth for who actually arrived, when, and how.

Attendance is the source of truth for:

- volunteer QR self-check-in
- organizer manual check-in/check-out
- attendance history (a volunteer's own, and an organizer's per-action list)
- "checked in" state surfaced on My Actions and the organizer participant list

`QrCheckInToken` is a separate, minimal server-side "current token pointer" — one row
per action, always overwritten on regenerate — that makes a signed QR token
revocable (a regenerated token invalidates the previous one even before it expires).

Reports and Admin Activity remain mocked (out of scope this phase, per the task
brief's explicit constraints) — no `admin_activity_log` persistence was added in this
phase, even though earlier architecture docs sketched an `ATTENDANCE_MANUAL_RECORDED`
activity-log entry for manual check-in; that logging call is deferred to the future
Reports/Admin-Activity phase, which is the only phase allowed to introduce that
table's persistence.

## Table / schema

`V5__attendance_and_qr_schema.sql`:

### `attendance`

| Column | Type | Notes |
|---|---|---|
| `id` | `CHAR(36)` | PK, application-generated UUID |
| `participation_id` | `CHAR(36)` | FK → `participations.id`, `UNIQUE`, `ON DELETE CASCADE` |
| `action_id` | `CHAR(36)` | FK → `actions.id`, `ON DELETE CASCADE` — denormalized copy of the owning participation's `action_id` |
| `user_id` | `CHAR(36)` | FK → `users.id`, `ON DELETE CASCADE` — denormalized copy of the owning participation's `user_id` |
| `status` | `VARCHAR(20)` | `CHECK (status IN ('CHECKED_IN','CHECKED_OUT'))`, default `CHECKED_IN` |
| `checked_in_at` | `DATETIME(6)` | |
| `checked_out_at` | `DATETIME(6)` NULL | `CHECK (status <> 'CHECKED_OUT' OR checked_out_at IS NOT NULL)` |
| `check_in_method` | `VARCHAR(10)` | `CHECK (check_in_method IN ('QR','MANUAL'))` |
| `recorded_by_organizer_id` | `CHAR(36)` NULL | FK → `users.id`, `ON DELETE RESTRICT`; `CHECK ((check_in_method='MANUAL') = (recorded_by_organizer_id IS NOT NULL))` |
| `created_at`/`updated_at`/`version` | | standard audit columns |

Indexes: `ix_attendance_action_id`, `ix_attendance_user_id`.

**Deviation from the architecture doc's sketched FK policy**: `fk_attendance_recorded_by`
uses `ON DELETE RESTRICT`, not the originally-sketched `ON DELETE SET NULL`. MySQL 8
refuses `SET NULL`/`SET DEFAULT` as a referential action on a column that is also
referenced by a `CHECK` constraint (`ERROR 1830`, verified empirically) — it cannot
guarantee the `CHECK` still holds after such a cascade without re-validating it.
`RESTRICT` is not a real-world limitation: users are never hard-deleted anywhere in
this application (same reasoning V4's own known-deviation note already used).

`attendance`'s three other FKs (to `participations`/`actions`/`users`) safely use
`ON DELETE CASCADE`, unlike `participations`' own outgoing FKs (see
`api-participation.md` § Table / schema) — `attendance` itself has no `STORED`
generated column, so the InnoDB restriction that forced those FKs to omit cascade
does not apply here. Verified empirically against the same MySQL 8.0.46 instance.

### `qr_check_in_tokens`

The server-side "current token pointer" for one action (ADR-6) — **not** the signed
JWT itself (never persisted) and **not** a history table.

| Column | Type | Notes |
|---|---|---|
| `action_id` | `CHAR(36)` | PK, FK → `actions.id`, `ON DELETE CASCADE` |
| `token_id` | `CHAR(36)` | matches the current JWT's `jti` claim |
| `issued_at` | `DATETIME(6)` | |
| `expires_at` | `DATETIME(6)` | `issued_at` + 10 minutes |
| `issued_by_organizer_id` | `CHAR(36)` | FK → `users.id`, `ON DELETE RESTRICT` |

No `version` column — an upsert (generate/regenerate) always fully replaces the row,
so there is nothing to optimistically lock.

## Relationships

- `attendance.participation_id → participations.id` (at most one attendance row per
  participation — `UNIQUE`)
- `attendance.action_id → actions.id`, `attendance.user_id → users.id` (denormalized,
  never independently updated — always copied from the owning participation at
  insert time)
- `qr_check_in_tokens.action_id → actions.id` (at most one active token pointer per
  action — the column is itself the PK)
- No relationship to `organizations` directly — ownership is always resolved through
  `action.organizationId`, the same pattern every other organizer-scoped domain uses.

## QR security model

Follows ADR-6 exactly — a signed HS256 JWT (reusing the existing `TokenSigner`/
`Hs256TokenSigner` the access token already uses, ADR-2), **not** a plain/predictable
id and **not** an unsigned base64url payload (the mock's own approach).

**Claims**: `actionId`, `organizerId`, `jti` (the token id), plus the standard `iat`/
`exp` `TokenSigner` already handles. No participant PII, no user id, no access or
refresh token material is ever embedded.

**Validation order**, identical for every consumer (`checkInByQr`, `validateToken`):

1. Signature verifies and the token has not expired (`QrTokenService.parse`) —
   otherwise `attendance.invalidToken` (malformed/bad signature) or
   `attendance.expiredToken` (valid signature, past `exp`), never the same code for
   both, and never collapsed to a 500.
2. The decoded `actionId` resolves to a real `Action` and its `qr_check_in_tokens`
   row's `token_id` **equals** the decoded `jti` — otherwise `attendance.invalidToken`.
   This is what makes regenerating a QR code invalidate the previous one even before
   it expires; the JWT's own signature/expiry alone cannot express that.
3. The decoded `organizerId` **equals** the action's real owning organizer
   (`organizationRepository.findById(action.organizationId).organizerUserId`) —
   otherwise `attendance.invalidToken`. A forged `organizerId` claim is
   indistinguishable from any other invalid token (ADR-6) — never a separate,
   more-informative error.

**TTL**: 10 minutes (`QrTokenService.QR_TOKEN_TTL_MINUTES`), matching the mock's own
constant, now backend-authoritative.

**Replay behavior**: a still-valid, still-current token remains scannable by
different volunteers until it expires or is regenerated (intentional — it identifies
an organizer/action check-in session, not a single participant). Duplicate check-in
by the *same* volunteer is a separate, independent guard (see § Duplicate/concurrency
guarantees).

**Raw token persistence — a deliberate deviation from the "GET returns the active
session" mock behavior**: the signed JWT string is never written to
`qr_check_in_tokens` (only its `token_id`) — nothing to leak from a database dump.
This means `GET /organizer/actions/{id}/qr-token` can never reconstruct a
previously-issued token and **always** returns 404 `attendance.qrSessionNotFound`
once ownership passes, even immediately after a successful `POST` to the same
endpoint. The frontend already treats a 404 here as "no active session yet" and
falls back to generating a fresh one (`generateCheckInSession`), which is always
safe — regeneration always supersedes (ADR-6). The one UX difference from the mock:
a page refresh now always mints a new QR code instead of reusing the exact same
image; the previous code is not invalidated by a mere refresh's own regenerate call,
so this is not disruptive to a volunteer mid-scan (its own token remains valid until
the *next* regenerate or its natural expiry).

## Check-in lifecycle

`AttendanceStatus`: `CHECKED_IN`, `CHECKED_OUT`. `NOT_CHECKED_IN` is never
persisted — implied by the absence of a row for a participation.

| From | To | Actor | Precondition |
|---|---|---|---|
| *(none)* | `CHECKED_IN` | volunteer (QR, self) or organizer (manual, on one of their own participants) | participation `CONFIRMED`; action check-in-eligible (see below); no existing attendance row for this participation; (QR only) within the check-in window |
| `CHECKED_IN` | `CHECKED_OUT` | organizer (owning, only) | — |

`CHECKED_OUT` is terminal — no re-entry back to `CHECKED_IN`.

### Action check-in eligibility (shared by every check-in method)

The approved state-machine documentation requires the action to be "published &
visible" for check-in — read here as the same **visibility**-level policy
`v_public_actions` already applies (lifecycle `PUBLISHED` **or** `CLOSED`, moderation
`APPROVED`, organization `APPROVED`), deliberately **broader** than *join*-eligibility
(`api-participation.md`'s narrower `PUBLISHED`-only rule). This resolves an ambiguity
the architecture docs left open (see § Known limitations) using the reading their own
wording most directly supports: a volunteer who joined while `PUBLISHED` must still
be able to check in after the organizer later moves the action to `CLOSED` — visibility
persists, only new joins stop. `DRAFT`/`CANCELLED` lifecycle, a non-`APPROVED`
moderation status, or a non-`APPROVED` organization all reject with
`attendance.actionNotJoinable` (409).

Implemented once, in `AttendanceEligibility.requireCheckInEligible()`, called
identically by QR generation, QR check-in, and manual check-in — never varied
per-method (the task brief's own explicit requirement).

### Check-in window (QR only, ADR-11)

`AttendanceEligibility.requireWithinCheckInWindow()` — opens 30 minutes before
`Action.startAt`, closes 180 minutes after it, computed as plain UTC `Instant`
arithmetic (`startAt` is already an absolute UTC instant in the entity; the action's
`timezone` column is display-only and never enters this comparison). Violating the
window returns `attendance.outsideCheckInWindow` (409).

**Never enforced for manual check-in** — organizer discretion is the entire reason
manual check-in exists (late arrival, a scan that failed, a volunteer without a
working camera). QR generation/regeneration is also never window-gated — an organizer
may prepare a code before the window opens; only the actual `POST
/attendance/check-in/qr` call enforces it.

## Volunteer QR generation

There is no "volunteer generates a QR" endpoint — the product direction (confirmed by
inspecting the pre-existing frontend before implementing) is the opposite of a
typical badge-scan flow: the **organizer** generates/displays one QR code per action,
and **volunteers scan it** with their own device camera
(`features/attendance/views/CheckInView.vue`, using the already-present
`vue-qrcode-reader` dependency — no new package installed). `OrganizerCheckInView.vue`
renders the organizer-issued token as a QR image client-side via the already-present
`qrcode` package. Nothing in PART 4/13 of the original task brief needed a bespoke
volunteer-generation endpoint given this existing, preserved UI direction.

## Endpoints

All under `/api/v1`, all requiring authentication.

| Method | Path | Roles | Request | Response |
|---|---|---|---|---|
| `POST` | `/organizer/actions/{actionId}/qr-token` | `ORGANIZER` (owner) | — | `QrSessionResponse`, 201 — generates/regenerates, always supersedes |
| `GET` | `/organizer/actions/{actionId}/qr-token` | `ORGANIZER` (owner) | — | `QrSessionResponse`, 200 \| 404 `attendance.qrSessionNotFound` (see § QR security model — always 404 in practice) |
| `GET` | `/organizer/actions/{actionId}/attendance` | `ORGANIZER` (owner) | query: `page`, `size` | `PageResponse<AttendanceResponse>`, 200 \| 404 |
| `POST` | `/attendance/check-in/qr` | `VOLUNTEER` | `QrCheckInRequest {token}` | `AttendanceResponse`, 201 |
| `POST` | `/attendance/check-in/manual` | `ORGANIZER` (owner of the participation's action) | `ManualCheckInRequest {participationId}` | `AttendanceResponse`, 201 |
| `POST` | `/attendance/{attendanceId}/check-out` | `ORGANIZER` (owner) | — | `AttendanceResponse`, 200 |
| `POST` | `/attendance/validate-token` | any authenticated | `QrCheckInRequest {token}` | `QrTokenValidationResponse {action}`, 200 |
| `GET` | `/attendance/me` | any authenticated | query: `page`, `size` | `PageResponse<AttendanceResponse>`, 200 |

## DTOs

```
AttendanceResponse         { id, participationId, actionId, userId, status, checkedInAt,
                              checkedOutAt, checkInMethod, recordedByOrganizerId }
QrSessionResponse           { token, expiresAt }
QrCheckInRequest            { token }
ManualCheckInRequest        { participationId }
QrTokenValidationResponse   { action: ActionSummaryResponse }
```

- `AttendanceResponse.recordedByOrganizerId` is context-dependent (same technique
  `UserSummaryResponse` already established): populated for the owning organizer's or
  an admin's view, always `null` on the checked-in volunteer's own view
  (`AttendanceMapper.toResponse(attendance, includeRecordedBy)`).
- `QrSessionResponse` never includes `tokenId`/`issuedByOrganizerId` — internal-only
  `QrCheckInToken` fields, never returned by any API.
- `QrCheckInRequest`/`ManualCheckInRequest` deliberately omit `userId`/`organizerId` —
  always derived from `CurrentUserProvider` (the JWT `sub` claim), never
  client-supplied.
- `MyActionResponse` (`api-participation.md`) and `OrganizerParticipantResponse` both
  gained a new `attendance: AttendanceResponse | null` field, batch-fetched via
  `AttendanceRepository.findByParticipationIdIn(...)` — never a per-row query (no
  N+1 attendance calls in either "My Actions" or the organizer participant list).

## Manual check-in — the `getParticipationById` seam, closed

`api-participation.md` left an explicit temporary seam: the frontend's
`getParticipationById(participationId)` had no real backend equivalent and always
returned `null`, so organizer-side manual check-in against a real participant always
failed with "not found." This phase closes it **without** adding a generic
"look up any participation by id" endpoint (which the task brief explicitly
prohibited as unsafe):

`AttendanceServiceImpl.checkInManually(organizerId, participationId)` resolves the
id entirely server-side and ownership-scoped:

1. `ParticipationRepository.findById(participationId)` (a plain JPA primary-key
   lookup — no new repository method needed, `findById` already exists for free on
   every `JpaRepository`) — unknown id → `attendance.participationNotFound` (404).
2. `ActionRepository.findById(participation.actionId)`, then compare
   `action.organizationId` against the authenticated organizer's own organization
   (`organizationRepository.findByOrganizerUserId(organizerId)`) — mismatch →
   `attendance.notOwner` (404, never 403 — non-disclosure policy, same as every other
   organizer-scoped lookup in this codebase).

The frontend's own `getParticipationById` stub was deleted from
`participation.service.js` entirely — `attendance.service.js`'s
`checkInManually(_organizerId, participationId)` now just posts the raw
`participationId` straight to `POST /attendance/check-in/manual` and lets the
backend do the resolution/ownership work, with zero client-side lookup step.

## Organizer scanning (validation order for `POST /attendance/check-in/qr`)

1. Parse/verify the token (§ QR security model steps 1–3).
2. Action check-in eligibility (§ Check-in lifecycle).
3. Check-in window (QR only, § Check-in lifecycle).
4. Resolve the scanning volunteer's own `CONFIRMED` participation for that action
   (`ParticipationRepository.findByUserIdAndActionIdAndStatus`) — none →
   `attendance.notConfirmed` (409). The scanning volunteer's identity comes from
   their own bearer token, never the QR payload — the token only ever identifies an
   action + organizer, never a participant (§ QR security model).
5. Lock the participation row (`ParticipationRepository.findByIdForUpdate`) and check
   no attendance row exists yet — otherwise `attendance.alreadyCheckedIn` (409).
6. Insert the `attendance` row (`checkInMethod = QR`, `recordedByOrganizerId = null`).

`actionId` inside the QR payload is never trusted on its own — every check is
re-derived from the real `Action`/`Organization` rows the resolved `actionId` points
to, never from the claim alone.

## Manual check-in (validation order for `POST /attendance/check-in/manual`)

1. Resolve/authorize the participation (§ seam-closing section above).
2. Participation must be `CONFIRMED` → otherwise `attendance.notConfirmed` (409).
3. Action check-in eligibility (§ Check-in lifecycle) — **no window check**.
4. Lock the participation row and check no attendance row exists yet — otherwise
   `attendance.alreadyCheckedIn` (409).
5. Insert the `attendance` row (`checkInMethod = MANUAL`, `recordedByOrganizerId` =
   the authenticated organizer).

## Duplicate/concurrency guarantees

Exactly one `attendance` row can ever exist per participation:

- **Application-level guard**: the target `participations` row is locked
  (`SELECT ... FOR UPDATE` via `ParticipationRepository.findByIdForUpdate`) for the
  entire "no existing attendance row -> insert" sequence, for both the QR and manual
  paths — two concurrent check-in attempts for the same participation (a double-tap,
  or a QR/manual race) cannot both pass the "no existing row" check.
- **Database-level backstop**: `UNIQUE (participation_id)` on `attendance`. A
  `DataIntegrityViolationException` on insert is caught and rethrown as
  `attendance.alreadyCheckedIn` — defensive, since the row lock above already makes
  it unreachable in practice.

Verified with a real concurrent-request integration test (two threads racing the
same participation) — exactly one `201`, the other `409
attendance.alreadyCheckedIn`, and exactly one `attendance` row in the database
afterward. See the phase report's Backend Build and Tests section for the exact test
name/result.

## Check-out

`POST /attendance/{attendanceId}/check-out` — organizer-only, ownership resolved via
the attendance row's `action_id → actions.organizationId`. The row is locked
(`AttendanceRepository.findByIdForUpdate`); only a currently `CHECKED_IN` row can be
checked out (`attendance.notCheckedIn`, 409, covers both "no such row" and
"already checked out" — the same single code the mock already used for both cases).

## My Actions / organizer participant attendance integration

`ParticipationServiceImpl.myActions()` and `OrganizerParticipantServiceImpl.list()`
both batch-fetch attendance for the current page's participation ids in one extra
query each (`AttendanceRepository.findByParticipationIdIn`) and embed the result as
`MyActionResponse.attendance`/`OrganizerParticipantResponse.attendance` respectively
— `null` until checked in. `Participation.status` itself is never mutated by a
check-in; `CHECKED_IN` is not, and never becomes, a `ParticipationStatus` value.

The frontend continues to use its existing, independent
`GET /attendance/me`/`GET /organizer/actions/{id}/attendance` fetches (via
`attendance.store.js`) rather than the newly-embedded field — both approaches are now
backed by real data and functionally equivalent; the embedded field is available for
a future simplification but wiring it in was not required to close this phase's
scope, and changing that data-flow risked touching more UI than "preserve current
design" called for.

## Organizer demotion cascade

`OrganizerDemotionServiceImpl.demote()` gained the next explicit cascade step, in the
same slot the Participation phase established (right after the participation delete,
before the actions themselves are removed):

```java
if (!actionIds.isEmpty()) {
    participationRepository.deleteByActionIdIn(actionIds);
    attendanceRepository.deleteByActionIdIn(actionIds);
    qrCheckInTokenRepository.deleteByActionIdIn(actionIds);
}
```

`attendance` rows would also cascade automatically via `participation_id ON DELETE
CASCADE`, but the explicit call is kept for clarity/testability, matching the
established pattern. `qr_check_in_tokens` rows do **not** reference `participations`
at all (they key off `action_id` directly) — without this explicit call they would
never be cleaned up as a side effect of the participation cascade, so this call is
load-bearing, not just defensive-in-depth.

This only ever touches attendance/QR rows whose `action_id` belongs to the demoted
organizer's **own** organization. A volunteer's attendance history in any *other*
organization's actions is a completely disjoint set of `action_id`s and is never
touched — including when the demoted user is also, separately, a volunteer
elsewhere. Verified by both a unit test (mocked repositories, asserts the exact
action-id list passed to each `deleteByActionIdIn`) and a real-MySQL integration
test.

## Reports boundary

Reports and Admin Activity remain fully mocked (explicitly out of scope this phase).
No `admin_activity_log` table/entity/persistence was introduced, even though the
pre-existing architecture docs sketched an `ATTENDANCE_MANUAL_RECORDED` activity-log
entry for manual check-in — implementing that persistence is reserved for the future
Reports/Admin-Activity backend phase, which owns that table exclusively. The old
Reports mock may continue to consume its own mock attendance/action fixtures
unaffected; nothing in this phase changed or depends on those fixtures.

## Action cancellation and existing attendance

Not resolved or touched by this phase, by design (the task brief explicitly
prohibited resolving this adjacent, still-open question as a side effect of
Attendance work — see `api-participation.md` § Action cancellation implications for
the same boundary already established for Participation). An action being cancelled
after a volunteer has already checked in does not delete or alter that `attendance`
row — attendance is historical data and remains visible in My Actions/organizer
history exactly as before the cancellation.

## Frontend files migrated

- `features/attendance/services/attendance.service.js` — real API (`httpClient`),
  replacing every mock/localStorage read entirely
- `features/attendance/stores/attendance.store.js` — unchanged in shape (same
  exported state/actions every consuming view already used), now backed by real data;
  `validateToken(token, lang)` gained an optional locale parameter forwarded to the
  service so a validated action's title/date come back already localized
- `features/attendance/views/CheckInView.vue` — same scanner UI, `resolvedAction`
  now reads the normalized `ActionSummaryResponse` shape (a single localized `title`
  string, a `date`/`startTime` pair) instead of the mock's raw bilingual object
- `features/attendance/views/OrganizerCheckInView.vue` — unchanged (already read
  `attendanceStore.qrSession`/`actionAttendance` through the store, which now serves
  real data transparently)
- `features/organizer/views/OrganizerParticipantsView.vue`,
  `features/participation/views/MyActionsView.vue`,
  `features/participation/components/MyActionCard.vue` — unchanged; all already
  consumed `attendanceStore.getByParticipationId`/`actionAttendance`, now real
- `features/participation/services/participation.service.js` — `getParticipationById`
  stub removed entirely (zero remaining consumers)

New shared helper: `services/normalizeApiAttendance.js` (`normalizeApiAttendance`) —
maps the backend's `AttendanceStatus`/`CheckInMethod` enum values onto the existing
`attendanceStatus.js` camelCase ids the frontend already used throughout the mock
phase, so no consuming component needed to change its comparisons.

## Mocks removed

- `features/attendance/mocks/attendance.storage.js` (localStorage, key
  `onehelp.attendance`)
- `features/attendance/mocks/qrSession.storage.js` (localStorage, key
  `onehelp.attendance.qrSession`)
- `features/attendance/utils/qrToken.js` (the unsigned base64url mock token)

## Mocks retained (unrelated to Attendance, still load-bearing elsewhere)

- `features/actions/utils/actionVisibility.js`, `features/actions/mocks/actions.mock.js`,
  `features/organizer/mocks/organizerActions.storage.js` — no longer imported by
  `attendance.service.js` (which is fully real now), but still load-bearing for
  `admin/mocks/actionModeration.storage.js`, `admin/mocks/organizations.storage.js`,
  `admin/mocks/organizations.mock.js`, and `admin/services/reports.service.js` — all
  still-mocked Admin/Reports domains, unrelated to and unaffected by this phase.
- `features/attendance/utils/checkInWindow.js` — retained and unchanged; still drives
  `OrganizerCheckInView.vue`'s informational "outside the usual window" notice for the
  organizer, now alongside (not instead of) the backend's own hard `POST
  /attendance/check-in/qr`-time window enforcement (ADR-11). This is not a mock in the
  sense of standing in for a missing backend call — it is a deliberately
  UI-only advisory, since the real gate now lives entirely server-side.
- All Admin Activity / Reports mocks — untouched, unrelated to Attendance.

## Security verification

- `POST /attendance/check-in/qr`: `VOLUNTEER` only; `POST /attendance/check-in/manual`,
  `POST /attendance/{id}/check-out`, both `/organizer/actions/{id}/qr-token`
  endpoints, and `GET /organizer/actions/{id}/attendance`: `ORGANIZER` only.
  `POST /attendance/validate-token` and `GET /attendance/me`: any authenticated role.
- Every mutating endpoint re-derives the caller's identity from
  `CurrentUserProvider` — `userId`/`organizerId` are never client-supplied fields on
  any request DTO.
- Ownership never comes from a client-supplied id alone: `participationId`,
  `attendanceId`, and `actionId` path/body values are always re-verified against the
  authenticated organizer's own organization before any read or write proceeds.
- 404, never 403, for "exists but not yours" (`attendance.notOwner`,
  `attendance.participationNotFound`) — consistent with every other organizer-scoped
  endpoint in this codebase.
- No access token, refresh token, or participant PII is ever embedded in a QR
  payload — only `actionId`/`organizerId`/`jti`.
- The raw signed QR JWT is never logged and never persisted to the database (see §
  QR security model).

## Known limitations

- The action check-in eligibility rule ("published & visible" vs. the narrower
  join-eligibility rule) resolves a genuine ambiguity the architecture docs left open
  — see § Action check-in eligibility above for the exact reasoning. Revisit if a
  future ADR resolves this explicitly.
- `GET /organizer/actions/{id}/qr-token` always 404s by design (§ QR security model)
  — this is not a bug, but it does mean the endpoint currently carries no information
  beyond "does this organizer own this action."
- Action cancellation's effect on existing attendance remains unresolved (§ Action
  cancellation and existing attendance) — deliberately out of scope.
- No admin attendance-management UI/endpoints, no bulk editing, no exports, no
  certificates (all permanently excluded per the project's own constraints).

## Next integration requirements

OneHelp Reports Backend & Final Mock Removal — Volunteer Reports, Admin Review, Real
Domain Linking, Remaining Compatibility Cleanup & Incremental Frontend Integration.
This is the natural next phase: Actions, Participation, and Attendance are all real
now, so a large part of the remaining mock/fixture chain (`organizerActions.storage.js`,
`actions.mock.js`, `actionVisibility.js`, admin moderation/organization mocks) may
finally have zero consumers once Reports/Admin Activity's own domain data goes real —
but that determination belongs to that phase, not this one.
