# API Discovery — Participation

Status: implemented against the real backend (MySQL-backed). Replaces
`features/participation/services/participation.service.js`'s mock and
`onehelp.participations` localStorage entirely.

## Domain overview

A `Participation` records one volunteer's relationship to one `Action`. It is its
own aggregate root — not a child of `Action` — because its lifecycle (join/cancel)
is driven by the volunteer, not the action. A user may have at most one *active*
(`CONFIRMED`) participation per action at a time; rejoining after a cancellation
always inserts a brand-new row (history is preserved, never overwritten).

Participation is the source of truth for:

- joining/cancelling an action
- an action's real `registeredCount` (everywhere: public, organizer, admin)
- an action's `FULL` display status
- "My Actions" (a volunteer's own participation history)
- an organizer's real participant list for their own action

Attendance/QR check-in remain mocked (out of scope this phase) — see § Attendance
boundary.

## Table / schema

`V4__participations_schema.sql`:

| Column | Type | Notes |
|---|---|---|
| `id` | `CHAR(36)` | PK, application-generated UUID |
| `user_id` | `CHAR(36)` | FK → `users.id` (no `ON DELETE CASCADE` — see below) |
| `action_id` | `CHAR(36)` | FK → `actions.id` (no `ON DELETE CASCADE` — see below) |
| `status` | `VARCHAR(20)` | `CHECK (status IN ('CONFIRMED','CANCELLED'))`, default `CONFIRMED` |
| `joined_at` | `DATETIME(6)` | |
| `cancelled_at` | `DATETIME(6)` NULL | `CHECK (status <> 'CANCELLED' OR cancelled_at IS NOT NULL)` |
| `active_confirmation_key` | `CHAR(73)` GENERATED | `CASE WHEN status='CONFIRMED' THEN CONCAT(user_id,':',action_id) ELSE NULL END`, `UNIQUE` — MySQL's replacement for a PostgreSQL partial unique index; non-confirmed rows generate `NULL`, and `UNIQUE` permits unlimited `NULL`s |
| `created_at`/`updated_at`/`version` | | standard audit columns |

Indexes: `ix_participations_action_id`, `ix_participations_user_id` (the former also
backs the live `registeredCount` computation).

**Known deviation from the originally-documented FK design**: both FKs omit `ON
DELETE CASCADE`. MySQL 8 InnoDB refuses to create a foreign key with `ON DELETE
CASCADE`/`SET NULL` whose column is a base column of a `STORED` generated column
(verified empirically against MySQL 8.0.46 — `active_confirmation_key` is generated
from both `user_id` and `action_id`, so neither FK can cascade; this produces
`ERROR 1215: Cannot add foreign key constraint`). This is not a functional gap: the
one place a parent row is ever deleted (`OrganizerDemotionServiceImpl.demote()`)
already explicitly deletes the affected `participations` rows first, before deleting
the actions — the FK is a plain integrity guard, not the deletion mechanism. Users
are never hard-deleted anywhere in this application.

## Relationships

- `participations.user_id → users.id` (many participations per user)
- `participations.action_id → actions.id` (many participations per action)
- No relationship to `organizations` — Participation is associated only with a User
  and an Action, never directly with an Organization (per design).

## Participation lifecycle

Only two statuses exist: `CONFIRMED`, `CANCELLED`.

| From | To | Actor | Precondition |
|---|---|---|---|
| *(none)* | `CONFIRMED` | volunteer (self only) | action joinable (see § Join eligibility); no existing `CONFIRMED` row for this user+action; capacity available |
| `CONFIRMED` | `CANCELLED` | volunteer (self only) | — |

`CANCELLED → CONFIRMED` is **not** a valid transition — rejoining always inserts a
new row.

## Endpoints

All under `/api/v1`, all requiring authentication (see § Permissions).

| Method | Path | Roles | Request | Response | Notes |
|---|---|---|---|---|---|
| `POST` | `/actions/{actionId}/participate` | `VOLUNTEER` | — | `ParticipationResponse`, 201 | Join |
| `DELETE` | `/actions/{actionId}/participate` | `VOLUNTEER` | — | `ParticipationResponse`, 200 | Soft-cancel |
| `GET` | `/actions/{actionId}/participation` | `VOLUNTEER` | — | `ParticipationResponse`, 200 \| 404 | Caller's own current status for this action |
| `GET` | `/participations/me` | any authenticated | query: `status`, `page`, `size` | `PageResponse<MyActionResponse>`, 200 | "My Actions" |
| `GET` | `/organizer/actions/{actionId}/participants` | `ORGANIZER` (owner) | query: `status`, `page`, `size` | `PageResponse<OrganizerParticipantResponse>`, 200 \| 404 | Organizer's own real participant list |

**Security note (fixed this phase):** `SecurityConfig.PUBLIC_PATHS` previously
listed `/api/v1/actions/**` (a multi-segment wildcard) as permit-all. That would
have made `/api/v1/actions/{id}/participate` and `.../participation` reachable
without a token at the URL-authorization layer (method-security `@PreAuthorize`
would still have rejected it, but only as a second line of defense). The wildcard
was narrowed to `/api/v1/actions/*` (single segment — matches
`GET /actions/{id}` only), so every participation path now requires authentication
at the URL layer too.

## DTOs

```
ParticipationResponse    { id, actionId, status, joinedAt, cancelledAt }
MyActionResponse         { participation: ParticipationResponse, action: ActionSummaryResponse | null }
OrganizerParticipantResponse { participationId, status, joinedAt, cancelledAt, volunteer: UserSummaryResponse }
```

- `ParticipationResponse` never includes `userId` — sensitivity is "self", so the
  caller already knows whose it is.
- `MyActionResponse.action` reuses the existing `ActionSummaryResponse` (no
  duplicate Action model) and is resolved from the raw `Action` entity, not
  `v_public_actions` — a volunteer's own history must stay visible even after the
  action is later closed/cancelled/hidden.
- `OrganizerParticipantResponse.volunteer` reuses the existing `UserSummaryResponse`
  (includes `email` — organizers need to contact confirmed volunteers). No `User`
  entity, password data, or refresh-token data is ever exposed.

## Join eligibility (`POST .../participate`)

Checked in this order, inside the row-locked transaction:

1. Action must exist and not be `DRAFT` → otherwise `participation.actionNotFound`
   (404) — a `DRAFT` action is treated the same as "does not exist", the same
   non-disclosure policy public discovery already applies (ADR-13).
2. Action must not be `CLOSED`/`CANCELLED`, and `startAt` must still be in the
   future → otherwise `participation.actionClosed` (409). This is a judgment call
   made explicit here: the architecture docs describe `actionClosed` as covering
   "past-date and CLOSED/CANCELLED lifecycle status" without spelling out `DRAFT`
   separately, so `DRAFT` was placed with "not found" (existence-hiding) rather than
   "closed" (existence-disclosing).
3. Moderation must be `APPROVED` → otherwise `participation.actionNotModerated`
   (403).
4. Owning organization must be `APPROVED` → otherwise
   `participation.organizationNotApproved` (403).
5. Caller must not already have a `CONFIRMED` row for this action → otherwise
   `participation.alreadyJoined` (409).
6. `COUNT(*)` of `CONFIRMED` rows for the action must be `< capacity` → otherwise
   `participation.actionFull` (409).

Note this is a **narrower** eligibility than public *visibility*
(`v_public_actions` allows `PUBLISHED` **or** `CLOSED`) — a `CLOSED` action is
still publicly visible but is not joinable. This is the same public-visibility vs.
participation-eligibility distinction the architecture docs call out: two separate
checks, never one conflated boolean.

## Capacity locking — concurrency guarantee

`ParticipationServiceImpl.join()` calls `ActionRepository.findByIdForUpdate(actionId)`
first — a `SELECT ... FOR UPDATE` pessimistic write lock on the `actions` row, held
for the entire eligibility-check-then-insert. This serializes every concurrent join
attempt for the *same* action into one at a time (joins on other actions are
unaffected). The count-then-insert happens entirely inside that lock, so two
concurrent requests for the last slot can never both pass the capacity check.

A second, independent guard exists at the database level: the generated-column
`UNIQUE` index (`active_confirmation_key`) makes a duplicate `CONFIRMED` row for
the same user+action impossible even if application-level logic were ever
bypassed. `ParticipationServiceImpl.join()` catches a `DataIntegrityViolationException`
from this constraint and rethrows it as `participation.alreadyJoined` — defensive,
since the row lock already makes it unreachable in practice.

Verified with a real concurrent-request integration test
(`ParticipationIntegrationTest.realConcurrentJoinsOnTheLastSlotOnlyOneSucceeds`):
capacity 1, two volunteers join simultaneously via two real threads/HTTP calls —
exactly one gets `201`, the other gets `409 participation.actionFull`, and the
database ends up with exactly one `CONFIRMED` row.

Cancellation (`cancel()`) row-locks the specific participation
(`ParticipationRepository.findForUpdate`) for symmetry/clarity, though the
operation is naturally idempotent-safe even without it (a second cancel attempt
simply finds no `CONFIRMED` row and returns `participation.participationNotFound`).

## registeredCount integration

`registeredCount` is computed live everywhere — `ActionMapper` now injects
`ParticipationRepository` and replaces the previous hardcoded `0` with
`participationRepository.countByActionIdAndStatus(actionId, CONFIRMED)` in:

- `toSummary(PublicActionView)` — public list (`GET /actions`)
- `toDetails(PublicActionView)` — public details (`GET /actions/{id}`)
- `toOrganizerResponse(Action, ActionModeration)` — organizer + admin (both reuse
  this one method)
- `toSummaryFromAction(Action)` — **new**, used only by My Actions (see below)

No denormalized counter column exists anywhere (ADR-5) — every read is a real
`COUNT(*)` against `participations`.

`OrganizerActionServiceImpl.requireCapacityNotBelowConfirmed()` was similarly
updated to query the real confirmed count (previously hardcoded `0`) — capacity
edits are now genuinely rejected when they'd drop below the real confirmed count
(`action.capacityBelowConfirmed`, 409).

## FULL display status

`ActionMapper.computeDisplayStatus()` already accepted a real `registeredCount`
parameter (written that way during the Actions phase in anticipation of this one).
Feeding it the real count now makes `FULL` reachable for the first time:
`registeredCount >= capacity` → `FULL`. Verified: 1/2 → `OPEN`; 2/2 → `FULL`;
cancel one → 1/2 → `OPEN` again (all via `ParticipationIntegrationTest`).

**Bug found and fixed during this phase**: `computeDisplayStatus()` previously
only special-cased the `CLOSED` lifecycle status before falling through to the
date/capacity checks. It had never been exercised with `CANCELLED`, because that
method was previously only ever called with `v_public_actions` rows (which never
include `CANCELLED` actions). This phase's new `toSummaryFromAction()` — used for
"My Actions", which resolves the raw `Action` entity rather than the public view —
is the first call path that *can* pass a `CANCELLED` action (a volunteer who
joined before the organizer cancelled it). Without a fix, a cancelled action would
have displayed as `OPEN` or `COMPLETED` depending on its date, which is misleading
in a volunteer's own history. Fixed by treating `CANCELLED` the same as `CLOSED`
(both mean "visible in your history, not joinable") — no new
`ActionDisplayStatus` enum value was added, since `CLOSED` already carries the
correct meaning.

## My Actions contract

`GET /participations/me` returns every participation the caller has ever had
(any status), each row already carrying its Action's real `ActionSummaryResponse`
embedded — resolved server-side via a single batched `ActionRepository.findAllById(...)`
call (not N+1), so the frontend never needs a second per-row Action-detail fetch.
`action` is `null` only if the action can no longer be resolved — structurally
unreachable in practice given `Participation` always requires a valid `actionId` in
the same database, but the field stays nullable in the contract for robustness.

Frontend classification (Upcoming / Past / Cancelled) is unchanged from the mock
and computed client-side from real `startAt`/`status` — no relative-date tricks.

## Organizer participant contract

`GET /organizer/actions/{actionId}/participants` — ownership resolved exactly like
every other organizer-scoped Action endpoint: `organizationRepository
.findByOrganizerUserId(callerId)`, then the action must belong to that
organization or the caller gets `action.notFound` (404, never 403 — unknown vs.
foreign-owned are indistinguishable to the caller, matching the existing
non-disclosure policy). Returns both `CONFIRMED` and `CANCELLED` participants
(optionally filtered by `status` query param) so the organizer's UI can show/hide
cancelled history per its own existing rules.

## Cancellation / rejoin behavior

`DELETE .../participate` is a soft-cancel — `status → CANCELLED`, `cancelled_at`
stamped, the row is never deleted. A second cancel attempt (no `CONFIRMED` row
left) returns `participation.participationNotFound` (404) — stable, not a silent
no-op.

Rejoining after a cancellation always **inserts a new row** rather than reviving
the cancelled one (`CANCELLED → CONFIRMED` is not a valid transition) — full
join/cancel history is preserved per user per action, matching the mock's own
established behavior and the domain-model docs' explicit statement of this rule.

## Action cancellation implications

No ADR resolves whether an organizer cancelling/hiding/rejecting an action should
auto-cancel its existing confirmed participations — `risks-and-open-decisions.md`
item 21 flags this as still open. This phase makes **no change** to that behavior
(deliberately, to avoid guessing undocumented business rules): a participant's
`CONFIRMED` row survives the action being cancelled/closed by the organizer
unchanged. What *does* change: `registeredCount`/`FULL` display now correctly
reflects `CANCELLED` actions in a volunteer's own "My Actions" history (see § FULL
display status above) — a display-only correctness fix, not new cascade behavior.

## Organizer demotion cascade

`OrganizerDemotionServiceImpl.demote()` gained the one remaining cascade step:
before the existing action count/delete, it now collects the organization's own
action ids (`ActionRepository.findByOrganizationId`) and calls
`ParticipationRepository.deleteByActionIdIn(actionIds)` — an explicit delete (not
purely FK-driven, since the FK deliberately has no `ON DELETE CASCADE`, see §
schema above), inside the same transaction, before the actions themselves are
deleted.

This only ever touches participations whose `action_id` belongs to the demoted
organizer's **own** organization. A volunteer's participation history in any
*other* organization's actions is a completely disjoint set of `action_id`s and is
never touched — including when the demoted user is also, separately, a volunteer
elsewhere. Verified by both a unit test (mocked repositories, asserts the exact
action-id list passed to `deleteByActionIdIn`) and a real-MySQL integration test
(`demotionDeletesParticipationsForOwnedActionsButPreservesUnrelatedVolunteerHistory`).

## Attendance/QR boundary (resolved — see api-attendance-and-qr.md)

**Update from the Attendance & QR phase**: Attendance and QR are now real
(`docs/backend-discovery/api-attendance-and-qr.md`). The two remaining calls this
section used to describe are both closed:

- `getParticipation(userId, actionId)` — unchanged, still backed by the real
  `GET /actions/{actionId}/participation` endpoint.
- `getParticipationById(participationId)` — the stub described below no longer
  exists. It was **removed from `participation.service.js` entirely**, not
  replaced with a real equivalent of the same shape: `POST
  /attendance/check-in/manual` now accepts a `participationId` directly and
  resolves/authorizes it entirely server-side (`ParticipationRepository.findById`
  + an ownership check against the authenticated organizer), so the frontend never
  needs a "look up a participation by its bare id" call at all. See
  api-attendance-and-qr.md § Manual check-in for the full resolution.

The rest of this section is kept for historical context (it described the seam this
phase closed):

> `getParticipationById(participationId)` — **temporary stub, always returns
> `null`**. No real backend endpoint exists for "look up a participation by its
> own bare id" (participations are only ever looked up by action). This means
> organizer-side **manual check-in now always fails gracefully** ("participation
> not found") for a real participant, until Attendance's own backend phase adds
> the missing lookup (or this seam is revisited). This is a genuine, intentional
> regression scoped to the mocked Attendance domain — not a Participation bug —
> and is the clearest remaining "temporary seam" this phase leaves behind.

`checkedInAt`/attendance state is now real everywhere Participation data is
surfaced — see api-attendance-and-qr.md § My Actions / organizer participant
attendance integration.

## Permissions

| Action | Rule |
|---|---|
| Join/cancel/current-status | `VOLUNTEER` only (`@PreAuthorize("hasRole('VOLUNTEER')")`) — closes the mock's own gap (never enforced this at all before) |
| My Actions | Any authenticated role (empty result for a non-volunteer) |
| Organizer participants | `ORGANIZER` only, ownership enforced server-side |
| userId / organizerId | Never client-supplied anywhere — always derived from `CurrentUserProvider` (JWT `sub`) |

## Error codes

| Code | HTTP | Meaning |
|---|---|---|
| `participation.actionNotFound` | 404 | Unknown action, or `DRAFT` |
| `participation.actionClosed` | 409 | `CLOSED`/`CANCELLED` lifecycle, or past `startAt` |
| `participation.actionNotModerated` | 403 | Moderation not `APPROVED` |
| `participation.organizationNotApproved` | 403 | Owning organization not `APPROVED` |
| `participation.alreadyJoined` | 409 | Caller already has a `CONFIRMED` row |
| `participation.actionFull` | 409 | Capacity reached |
| `participation.participationNotFound` | 404 | No `CONFIRMED` row to cancel, or no participation of any status |
| `common.forbidden` | 403 | Wrong role (`@PreAuthorize` failure) |
| `common.unauthenticated` | 401 | No/invalid token |
| `action.notFound` | 404 | Organizer participant list — unknown/foreign-owned action (reused from the Actions domain, not a new code) |

`participation.invalidRequest` (422) was specified in error-contract.md but is not
reachable in this implementation — join/cancel take no request body, so there is
no field-level validation to fail.

## Frontend files migrated

- `features/participation/services/participation.service.js` — real API
- `features/participation/stores/participation.store.js` — real API, no
  localStorage
- `features/participation/components/ParticipationPanel.vue` — same UI, now emits
  `changed` after a successful join/cancel so `ActionDetailsView` can refresh the
  real count
- `features/participation/views/MyActionsView.vue` — reads the store's already-
  embedded `{participation, action}` entries directly, no more N+1
  `getActionById` resolution loop
- `features/actions/components/ActionCard.vue`,
  `features/actions/views/ActionDetailsView.vue` — dropped the
  `withOverlaidCount`/`countVersion` overlay; `registeredCount`/`status` are used
  directly from the (already real) Action API response
- `features/organizer/services/organizerActions.service.js` —
  `getOrganizerActionParticipants` now calls the real
  `GET /organizer/actions/{id}/participants` endpoint directly
- `features/organizer/components/OrganizerActionCard.vue`,
  `.../views/OrganizerActionDetailsView.vue`,
  `.../views/OrganizerDashboardView.vue`,
  `.../views/OrganizerActionFormView.vue`,
  `features/attendance/views/OrganizerCheckInView.vue`,
  `features/admin/views/AdminActionsView.vue` — all six removed their
  `getLocalConfirmedCount`/overlay call and now read `action.registeredCount`
  directly
- `features/admin/views/AdminOrganizationsView.vue` — action counts per
  organization now come from one real `getModeratedActions()` call grouped by
  `organizationId` (see docs/reports/2026-08-09-participation-backend-integration.md
  for the pre-existing bug this replaced) instead of the mock
  `isActionPubliclyVisible()`
- `features/admin/views/AdminActionsView.vue` — organizer name now comes from the
  real `OrganizerActionResponse.organizer` field (via `normalizeApiOrganizerAction`),
  not the mocked `getAllUsers()`

New shared helper: `services/normalizeApiParticipation.js`
(`normalizeApiParticipation`, `normalizeApiMyAction`, `normalizeApiOrganizerParticipant`).

## Mock files removed

- `features/participation/mocks/participations.storage.js` (localStorage — zero
  remaining consumers once the service/store were migrated)
- `features/participation/utils/participationCount.js`
  (`getLocalConfirmedCount`/`withOverlaidCount` — zero remaining consumers)

## Mock files retained (still load-bearing — Reports/Admin Activity out of scope)

**Update from the Attendance & QR phase**: `attendance.service.js` no longer imports
`actionVisibility.js` or `organizer/mocks/organizerActions.storage.js` — it is fully
real now (see api-attendance-and-qr.md). Both remain load-bearing for other
still-mocked domains:

- `features/actions/utils/actionVisibility.js` — still imported by
  `admin/mocks/*` consumers (see api-attendance-and-qr.md § Mocks retained)
- `features/actions/mocks/actions.mock.js` — still imported by
  `organizer/mocks/organizerActions.storage.js`, `admin/mocks/actionModeration.storage.js`,
  `admin/mocks/organizations.mock.js`
- `features/organizer/mocks/organizerActions.storage.js` — still imported by
  `admin/services/reports.service.js`, `admin/mocks/organizations.storage.js`
- `features/attendance/utils/checkInWindow.js` — retained, now a UI-only advisory
  alongside the backend's own hard window enforcement (see api-attendance-and-qr.md
  § Mocks retained)
- All Admin Activity / Reports mocks (`admin/mocks/activityLog.storage.js`,
  `reports.storage.js`, `userStatus.storage.js`) — untouched, unrelated to
  Participation

None of these were expanded, and none now influence any real Action, Participation,
or Attendance data — they remain confined to the still-mocked Reports/Admin-Activity
domains.

## Known limitations

- No admin participation-management UI/endpoints (not required this phase).
- No waiting list, no notifications on capacity events.
- Manual check-in against a real participation is now possible — resolved by the
  Attendance & QR phase, see api-attendance-and-qr.md § Manual check-in.
- `participation.invalidRequest` is specified but currently unreachable (no
  request body to validate).

## Next integration requirements

See the Suggested Next Feature in
`docs/reports/2026-08-09-participation-backend-integration.md` — Attendance & QR
Check-In is the natural next phase, and should close the `getParticipationById`
seam described above as part of its own scope.
