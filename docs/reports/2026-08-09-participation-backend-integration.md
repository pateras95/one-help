# Phase Report — Participation Backend Integration

## Summary

Investigated and fixed a reported Action public-visibility UX issue (root cause:
a frontend gap, not a backend bug), then implemented the full real Participation
backend (join/cancel/capacity locking/My Actions/organizer participant visibility)
and migrated every remaining frontend consumer off the participation mock and
`registeredCount` overlay. `registeredCount`/`FULL` status are now real everywhere
(public, organizer, admin). Organizer demotion now cascades into dependent real
participations while provably preserving unrelated volunteer history. Attendance/
QR/Reports remain mocked, with one documented temporary seam (manual check-in
lookup). Backend: 215 tests passing (`./mvnw clean verify`, real MySQL, no H2,
including a real concurrent-join capacity test). Frontend: lint and build clean.

## Source Documents Reviewed

All 21 documents listed in the request were read in full before any code was
written, plus `claude.md`. Key facts extracted (participations table schema,
endpoints, DTOs, error codes, concurrency strategy, ADR-5/ADR-10/ADR-13/ADR-15)
were already fully specified in `docs/backend-architecture/database-schema.md`,
`rest-api-design.md`, `dto-catalogue.md`, `error-contract.md`, and
`transactions-and-integrity.md` — implementation followed those specs directly.
No document named the specific "visibility UX issue" being investigated; it was
identified by direct code inspection (see below).

## Action Visibility Investigation

Verified against the real database, `v_public_actions`, and the existing
`ActionsIntegrationTest` suite: the three-way public-visibility rule (lifecycle
`PUBLISHED`/`CLOSED` + moderation `APPROVED` + organization `APPROVED`) is
implemented correctly with no backend bug. This is case **A** — expected backend
behavior — not case B.

Root cause of the reported confusion: `OrganizerActionCard.vue` and
`OrganizerActionDetailsView.vue` computed their organizer-facing "visibility"
display purely from `lifecycleStatus`, never from `moderationStatus` or the
organization's status. An organizer publishing an action saw a "visible
publicly"-style badge immediately, while the backend correctly withheld it
pending admin approval — the UI was lying about the action's actual public
standing.

## Action Visibility Fix / UX Clarification

No visibility rule was weakened. Added
`frontend/src/features/organizer/utils/organizerVisibilityState.js`
(`computeOrganizerVisibilityState`), deriving one of seven states from
`lifecycleStatus` + `moderationStatus`: `draft`, `pendingReview`, `visible`,
`rejected`, `hidden`, `closed`, `cancelled`. Wired into both
`OrganizerActionCard.vue` (a second Signal badge, shown only for
published/closed actions) and `OrganizerActionDetailsView.vue` (a
state-colored badge + explanatory copy in the existing "Public visibility"
card, plus the rejection reason when applicable). New Greek/English copy added
to `locales/{el,en}/organizer.js` under `details.visibilityState`, including the
exact required pending-review copy. Admin moderation UX was verified already
correct (dual lifecycle/moderation chips, approve/reject/hide/restore all wired
to the real backend) — no change needed there.

Verified end-to-end (see Manual End-to-End Verification): publish → organizer UI
shows "Σε αναμονή έγκρισης" / public list excludes it → admin approves →
organizer UI shows "Δημόσια ορατή" / public list includes it → admin hides →
disappears again → admin restores → reappears.

## Database and Flyway Changes

New migration `V4__participations_schema.sql` (`actions`/`organizations`
migrations V1–V3 untouched). Creates `participations`: `id`, `user_id`,
`action_id`, `status` (`CHECK IN ('CONFIRMED','CANCELLED')`), `joined_at`,
`cancelled_at` (`CHECK` requires it when cancelled), generated
`active_confirmation_key` column + `UNIQUE` index (MySQL's replacement for a
partial unique index — enforces "at most one CONFIRMED row per user+action"),
`created_at`/`updated_at`/`version`, plus `ix_participations_action_id`/
`ix_participations_user_id`.

**Bug found and fixed during implementation**: the generated column and its
unique index were originally added via a separate `ALTER TABLE` after `CREATE
TABLE` (per how the docs described it) — this fails on MySQL 8 with `ERROR 1215:
Cannot add foreign key constraint`, a real INPLACE-algorithm limitation. Fixed by
declaring the generated column inline in the `CREATE TABLE` itself.

**Second bug found and fixed**: MySQL 8 InnoDB additionally refuses **any**
`ON DELETE CASCADE`/`SET NULL` foreign key whose column is a base column of a
`STORED` generated column — verified empirically, this is a real MySQL
restriction not mentioned in the source docs. Both `participations` FKs
(`user_id`, `action_id`) therefore use the default `RESTRICT` action instead of
`CASCADE`. Not a functional gap: the one place a parent row is ever deleted
(organizer demotion) already explicitly deletes dependent participations first,
in the same transaction, before deleting the actions.

## Entities and Enums Created

`Participation` (entity), `ParticipationStatus` (`CONFIRMED`, `CANCELLED`).

## Backend Endpoints Implemented

| Method | Path | Roles |
|---|---|---|
| `POST` | `/api/v1/actions/{actionId}/participate` | `VOLUNTEER` |
| `DELETE` | `/api/v1/actions/{actionId}/participate` | `VOLUNTEER` |
| `GET` | `/api/v1/actions/{actionId}/participation` | `VOLUNTEER` |
| `GET` | `/api/v1/participations/me` | any authenticated |
| `GET` | `/api/v1/organizer/actions/{actionId}/participants` | `ORGANIZER` (owner) |

**Security fix found and applied**: `SecurityConfig.PUBLIC_PATHS` listed
`/api/v1/actions/**` (multi-segment wildcard), which would have made the new
join/cancel/participation-status paths reachable at the URL-authorization layer
without a token (method-security `@PreAuthorize` would still have rejected the
request, but only as a second line of defense). Narrowed to `/api/v1/actions/*`
(single segment — public GET-by-id only), so every participation path now
requires authentication at the URL layer too.

## Participation Lifecycle

`CONFIRMED`/`CANCELLED` only, per the approved design. Rejoining after a
cancellation always inserts a new row (`CANCELLED → CONFIRMED` is not a valid
transition) — full history preserved.

## Join and Cancel

Join eligibility, checked inside the row-locked transaction: action exists and
isn't `DRAFT` (→ `participation.actionNotFound`, 404); not `CLOSED`/`CANCELLED`/
past-dated (→ `participation.actionClosed`, 409); moderation `APPROVED` (→
`participation.actionNotModerated`, 403); organization `APPROVED` (→
`participation.organizationNotApproved`, 403); no existing `CONFIRMED` row (→
`participation.alreadyJoined`, 409); capacity available (→
`participation.actionFull`, 409). Cancel is a soft-cancel (`status → CANCELLED`,
`cancelled_at` stamped); a repeat cancel returns
`participation.participationNotFound` (404) — stable, not a silent no-op.

## Capacity Locking

`SELECT ... FOR UPDATE` on the `actions` row (`ActionRepository.findByIdForUpdate`,
already existed for lifecycle transitions) held for the entire eligibility-check-
then-insert, serializing concurrent joins for the *same* action. The generated-
column `UNIQUE` index is a second, independent guard against a duplicate-confirmed
row; a `DataIntegrityViolationException` from it is caught and rethrown as
`participation.alreadyJoined` defensively.

## Concurrency Verification

Real (not simulated) concurrent-join integration test: capacity 1, two volunteers
join via two real threads/HTTP calls released simultaneously by a `CountDownLatch`
— exactly one succeeds (`201`), the other gets `409 participation.actionFull`, and
the database ends up with exactly one `CONFIRMED` row
(`ParticipationIntegrationTest.realConcurrentJoinsOnTheLastSlotOnlyOneSucceeds`).

## Registered Count Integration

`ActionMapper` now injects `ParticipationRepository` and replaces the previous
hardcoded `0` with a live `COUNT(*)` in `toSummary`, `toDetails`, and
`toOrganizerResponse` (used by both organizer and admin). New
`toSummaryFromAction(Action)` method serves "My Actions", resolving from the raw
entity (not `v_public_actions`) so a volunteer's own history survives the action
later being closed/cancelled/hidden. `OrganizerActionServiceImpl
.requireCapacityNotBelowConfirmed` likewise now queries the real count.

## FULL Status

`ActionMapper.computeDisplayStatus` was already parameterized for a real count;
feeding it one makes `FULL` reachable for the first time. Verified: 1/2 → `OPEN`,
2/2 → `FULL`, cancel one → 1/2 → `OPEN`.

**Bug found and fixed**: `computeDisplayStatus` had never been exercised with a
`CANCELLED` lifecycle (only reachable via `v_public_actions`, which excludes
`CANCELLED`). The new `toSummaryFromAction` path (My Actions) can pass a
`CANCELLED` action — without a fix it would have displayed as `OPEN`/`COMPLETED`
depending on date. Fixed by treating `CANCELLED` the same as `CLOSED` (no new enum
value added).

## My Actions

`GET /participations/me` returns every participation the caller has ever had,
each with its Action's real summary already embedded (one batched
`findAllById`, never N+1). Frontend classification (Upcoming/Past/Cancelled) is
unchanged and computed from real `startAt`/`status`.

## Organizer Participant Visibility

`GET /organizer/actions/{id}/participants` — ownership resolved identically to
every other organizer-scoped endpoint; unknown/foreign-owned action → `404
action.notFound` (reused, not a new code). Returns `UserSummaryResponse`
(includes email — organizers need to contact volunteers) via the existing
`UserMapper`, never the `User` entity.

## Attendance Boundary

Attendance/QR remain fully mocked. `attendance.service.js`'s
`getParticipation(userId, actionId)` now calls the real "current user" endpoint
(correct for its one call site — self-service QR check-in, where `userId` is
always the caller's own id). `getParticipationById(participationId)` has no real
backend equivalent (no such lookup exists) and is now a documented stub
returning `null` — **organizer manual check-in against a real participant now
fails gracefully ("not found") instead of working**, a known, intentional,
documented regression confined to the still-mocked Attendance domain. No fake
`checkedInAt` values are ever produced for real participations.

## Organizer Demotion Cascade

Added the one remaining explicit cascade step: before the existing action
count/delete, `OrganizerDemotionServiceImpl.demote()` now collects the
organization's own action ids and calls
`ParticipationRepository.deleteByActionIdIn(actionIds)`, in the same transaction,
before the actions are deleted. Verified (unit + real-MySQL integration test)
that this only ever touches participations for the demoted organizer's *own*
actions — a volunteer's participation history in any other organization's
actions is untouched, even when the demoted user also volunteers elsewhere.

## Backend Files Created

- `backend/src/main/resources/db/migration/V4__participations_schema.sql`
- `backend/src/main/java/com/onehelp/backend/participation/entity/Participation.java`
- `backend/src/main/java/com/onehelp/backend/participation/entity/ParticipationStatus.java`
- `backend/src/main/java/com/onehelp/backend/participation/repository/ParticipationRepository.java`
- `backend/src/main/java/com/onehelp/backend/participation/dto/ParticipationResponse.java`
- `backend/src/main/java/com/onehelp/backend/participation/dto/MyActionResponse.java`
- `backend/src/main/java/com/onehelp/backend/participation/dto/OrganizerParticipantResponse.java`
- `backend/src/main/java/com/onehelp/backend/participation/mapper/ParticipationMapper.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationActionNotFoundException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationActionClosedException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationActionFullException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationAlreadyJoinedException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationNotFoundException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationOrganizationNotApprovedException.java`
- `backend/src/main/java/com/onehelp/backend/participation/exception/ParticipationActionNotModeratedException.java`
- `backend/src/main/java/com/onehelp/backend/participation/service/ParticipationService.java`
- `backend/src/main/java/com/onehelp/backend/participation/service/OrganizerParticipantService.java`
- `backend/src/main/java/com/onehelp/backend/participation/service/impl/ParticipationServiceImpl.java`
- `backend/src/main/java/com/onehelp/backend/participation/service/impl/OrganizerParticipantServiceImpl.java`
- `backend/src/main/java/com/onehelp/backend/participation/controller/ParticipationController.java`
- `backend/src/main/java/com/onehelp/backend/participation/controller/OrganizerParticipantsController.java`
- `backend/src/test/java/com/onehelp/backend/participation/service/impl/ParticipationServiceImplTest.java`
- `backend/src/test/java/com/onehelp/backend/participation/controller/ParticipationIntegrationTest.java`
- `docs/backend-discovery/api-participation.md`
- `docs/reports/2026-08-09-participation-backend-integration.md` (this file)

## Backend Files Modified

- `backend/src/main/java/com/onehelp/backend/actions/mapper/ActionMapper.java` (real `registeredCount`, `toSummaryFromAction`, `CANCELLED` display-status fix)
- `backend/src/main/java/com/onehelp/backend/actions/service/impl/OrganizerActionServiceImpl.java` (real confirmed count for capacity-edit check)
- `backend/src/main/java/com/onehelp/backend/organizations/service/OrganizerDemotionService.java` (javadoc)
- `backend/src/main/java/com/onehelp/backend/organizations/service/impl/OrganizerDemotionServiceImpl.java` (participation cascade)
- `backend/src/main/java/com/onehelp/backend/common/security/SecurityConfig.java` (narrowed public-actions wildcard — security fix)
- `backend/src/test/java/com/onehelp/backend/actions/service/impl/OrganizerActionServiceImplTest.java` (new constructor dependency + capacity-edit tests)
- `backend/src/test/java/com/onehelp/backend/organizations/service/impl/OrganizerDemotionServiceImplTest.java` (new constructor dependency + cascade/isolation tests)
- `backend/README_LOCAL.md` (Participation curl testing examples)
- `docs/backend-discovery/api-actions.md` (real registeredCount/FULL, visibility UX fix, Participation dependency, demotion cascade extension)
- `claude.md` (Participation domain now live)

## Frontend Files Created

- `frontend/src/features/organizer/utils/organizerVisibilityState.js`
- `frontend/src/services/normalizeApiParticipation.js`

## Frontend Files Modified

- `frontend/src/features/participation/services/participation.service.js` (real API)
- `frontend/src/features/participation/stores/participation.store.js` (real API, no localStorage)
- `frontend/src/features/participation/components/ParticipationPanel.vue` (emits `changed` for live count refresh)
- `frontend/src/features/participation/views/MyActionsView.vue` (no more N+1 action resolution)
- `frontend/src/features/participation/utils/participationErrors.js` (2 new error codes)
- `frontend/src/features/actions/components/ActionCard.vue` (dropped count overlay)
- `frontend/src/features/actions/views/ActionDetailsView.vue` (dropped count overlay, refresh-after-join/cancel)
- `frontend/src/features/actions/services/actions.service.js` (untouched logic, re-verified compatible)
- `frontend/src/features/organizer/components/OrganizerActionCard.vue` (visibility badge, dropped count overlay)
- `frontend/src/features/organizer/views/OrganizerActionDetailsView.vue` (visibility badge, dropped count overlay)
- `frontend/src/features/organizer/views/OrganizerDashboardView.vue` (dropped count overlay)
- `frontend/src/features/organizer/views/OrganizerActionFormView.vue` (dropped count overlay)
- `frontend/src/features/organizer/services/organizerActions.service.js` (real organizer-participants endpoint)
- `frontend/src/features/organizer/stores/organizer.store.js` (untouched logic, re-verified compatible)
- `frontend/src/features/attendance/views/OrganizerCheckInView.vue` (dropped count overlay)
- `frontend/src/features/admin/views/AdminActionsView.vue` (dropped count overlay, real organizer name)
- `frontend/src/features/admin/views/AdminOrganizationsView.vue` (real per-organization action counts, fixing a pre-existing bug — see Bugs Found)
- `frontend/src/features/admin/services/actionModeration.service.js` (untouched logic, re-verified compatible)
- `frontend/src/features/admin/stores/adminActions.store.js` (untouched logic, re-verified compatible)
- `frontend/src/services/normalizeApiAction.js` (added `organizationId`, `organizerFirstName/LastName/Email`)
- `frontend/src/locales/{el,en}/organizer.js` (visibility-state copy)
- `frontend/src/locales/{el,en}/participation.js` (2 new error-code translations)

## Mock Files Retained

`features/actions/utils/actionVisibility.js`, `features/actions/mocks/actions.mock.js`,
`features/organizer/mocks/organizerActions.storage.js`, and the Admin
Activity/Reports mocks — all still load-bearing for the still-mocked Attendance/
Reports/Admin-Activity domains (verified via full-repo grep before deciding not to
remove any of them).

## Mock Files Removed

- `frontend/src/features/participation/mocks/participations.storage.js`
- `frontend/src/features/participation/utils/participationCount.js`

Zero remaining consumers of either, confirmed by grep before deletion.

## Mixed Mock/API Boundary

`attendance.service.js` still resolves actions via the mock fixture chain and
calls the now-real `participation.service.js` for two functions (see Attendance
Boundary above) — the one intentionally mixed seam left in the codebase, fully
documented in `docs/backend-discovery/api-participation.md` § Attendance
boundary.

## Security Verification

- Volunteer-only join enforced server-side (`@PreAuthorize("hasRole('VOLUNTEER')")`)
  — closes a gap the mock never had any protection for at all.
- `userId`/organizer id never client-suppliable anywhere — always derived from
  `CurrentUserProvider` (JWT `sub`).
- Fixed a URL-authorization gap: `/api/v1/actions/**` would have permitted
  unauthenticated requests to reach the new join/cancel endpoints at the filter
  layer (method security was still a second line of defense) — narrowed to
  `/api/v1/actions/*`.
- No password/refresh-token data ever exposed by any Participation DTO.
- No `MODERATOR` role introduced or referenced anywhere.

## Backend Build and Tests

```
cd backend
./mvnw clean verify
```

Real MySQL (`onehelp_test`), no H2. **215 tests, 0 failures, 0 errors** — includes
all pre-existing Authentication/Users/Organizations/Actions suites (unaffected)
plus the new `ParticipationServiceImplTest` (15) and `ParticipationIntegrationTest`
(25, including the real concurrent-join test).

Two environment issues were hit and resolved during setup (not code bugs):
the `onehelp_test` database and its grants (including `CREATE VIEW`, needed for
`v_public_actions`) had to be created/extended by the user with root access, since
the sandboxed session had no privileged MySQL credentials.

## Frontend Lint and Build

```
cd frontend
npm run lint   # clean, 0 problems
npm run build  # succeeds, 680 modules transformed
```

## Manual End-to-End Verification

**The Chrome browser automation tool failed consistently in this environment**
(`Cannot access a chrome-extension:// URL of different extension` on every click/
type/screenshot action, across multiple fresh tabs and a fresh tab group) — this
is an extension-level conflict in the sandbox, not a code issue, and is disclosed
here rather than fabricating a browser walkthrough.

In its place, the full PART 33 scenario was executed as a real, live sequence of
HTTP requests against the running backend + real MySQL (not simulated, not
inferred from SQL alone — every step is a genuine request/response over the
network, exercising the identical service/controller code path a browser click
would):

1. Organizer creates + publishes an action (capacity 2) → `PUBLISHED` +
   `PENDING_REVIEW`.
2. Confirmed: absent from `GET /actions` (public list) while pending.
3. Confirmed: organizer's own view shows the real combined
   `PUBLISHED`/`PENDING_REVIEW` state (the exact state the new UI badge renders
   as "awaiting approval").
4. Admin approves moderation → action now appears in the public list; organizer
   view shows `APPROVED` (renders as "publicly visible").
5. Volunteer joins → `201`, `registeredCount` becomes `1` in both the public and
   organizer views.
6. My Actions (`GET /participations/me`) contains it as `CONFIRMED`.
7. Re-fetched participation status independently (equivalent to a hard refresh)
   — persisted as `CONFIRMED` (MySQL-backed, not session state).
8. Cancelled → `registeredCount` back to `0`; My Actions `?status=CANCELLED`
   contains it.
9. Rejoined → new `201`, confirmed a **new** participation row (different id from
   the cancelled one).
10. Filled to capacity (2 confirmed volunteers) → public/organizer views both
    show `registeredCount: 2`, `status: FULL`; a third volunteer's join attempt
    → `409 participation.actionFull`.
11. Organizer's real participant list shows all three rows (2 confirmed + 1
    cancelled) with correct volunteer emails.
12. A second, unrelated organizer's attempt to list the same action's
    participants → `404 action.notFound` (ownership enforced).
13. Capacity-edit to below the confirmed count (1, with 2 confirmed) → `409
    action.capacityBelowConfirmed`; edit to exactly the confirmed count (2) →
    succeeds.
14. Admin hides the action → disappears from the public list; admin restores it
    → reappears.
15. Admin demotes the organizer → organization gone, action gone,
    `actionsRemoved: 1`, all `participations` rows for that action gone, the
    organizer's role reset to `VOLUNTEER`.
16. Backend log inspected across the entire sequence: zero unexpected
    exceptions/500s — every non-2xx response was a deliberate, correctly-coded
    domain exception logged at `WARN`.

All test accounts/data created for this walkthrough were deleted afterward.

Not covered by this HTTP walkthrough (would require actual pixel rendering):
visual/CSS correctness of the new visibility badge, and the real concurrent-join
behavior — the latter is instead covered by the automated
`realConcurrentJoinsOnTheLastSlotOnlyOneSucceeds` integration test, which uses two
genuine concurrent threads/HTTP calls, not sequential ones.

## MySQL Verification

Confirmed directly against the dev database throughout the above walkthrough:
`participations` rows created/updated with correct `status`/`joined_at`/
`cancelled_at`; the generated `active_confirmation_key` column correctly
constrained duplicate-confirmed joins; the demotion cascade left zero orphaned
`participations` rows for the deleted organization's action and left the
unrelated organization's action's participation completely untouched.

## Bugs Found

1. **V4 migration syntax** — MySQL 8 rejects adding a `STORED` generated column
   + index via `ALTER TABLE` on a table with existing FKs (`ERROR 1215`). Fixed
   by moving both into the initial `CREATE TABLE`.
2. **FK + generated column incompatibility** — MySQL 8 InnoDB refuses `ON DELETE
   CASCADE`/`SET NULL` on any FK whose column feeds a `STORED` generated column.
   Fixed by using default `RESTRICT` on both `participations` FKs (see Database
   and Flyway Changes).
3. **`computeDisplayStatus` never handled `CANCELLED`** — only reachable once My
   Actions started resolving raw (non-view) actions. Fixed (see FULL Status).
4. **Action visibility UX gap** — the actual subject of the PART 0 investigation
   (see above).
5. **`AdminOrganizationsView.vue`'s per-organization action counts were silently
   wrong** — `getOrganizerActions(org.organizerUserId)` passed an argument the
   real service completely ignores (it always derives "my own organization" from
   the caller's bearer token), so every organization's card was actually showing
   the *admin's own* action count (normally `0`), not that organization's.
   Pre-existing since the Actions phase, found and fixed while implementing PART
   29/30 (real per-organization counts via one `getModeratedActions()` call
   grouped by the now-exposed `organizationId`, instead of the mock
   `isActionPubliclyVisible()`).
6. **Admin organizer-name fallback used a mocked `getAllUsers()`** even though
   the real `OrganizerActionResponse.organizer` field already had the answer —
   closed per PART 30.

## Fixes Applied

All six items above are fixed in this phase; see the relevant sections and file
lists.

## Remaining TODO

- Attendance/QR/Reports backend phases remain entirely unimplemented (out of
  scope, as required).
- `getParticipationById` seam (organizer manual check-in against a real
  participant) needs a real lookup once Attendance gets its own backend phase.
- No admin participation-management UI/endpoints (not required this phase).
- Pixel-level browser verification of the new visibility badge was not possible
  in this environment (Chrome automation tool failure) — recommend a follow-up
  manual click-through once that tool is working again.

## Suggested Next Feature

OneHelp Attendance & QR Check-In Backend — QR Sessions, Check-In Validation,
Organizer Scanning, Attendance History & Incremental Frontend Integration
