# Phase Report — Actions Backend Integration

**Date:** 2026-08-07

## Summary

Implemented the real Actions backend domain (Spring Boot + MySQL) and wired the
frontend's public discovery, organizer, and admin Actions features onto it, replacing
their mocked data. The backend is now the source of truth for public action discovery,
organizer action CRUD/lifecycle, admin action moderation and lifecycle management,
location/map data, and the organization→actions relationship. The organizer demotion
cascade now deletes real actions and returns a real count. Participation, Attendance,
QR, Reports, and Admin Activity persistence remain explicitly out of scope and were
not touched.

## Source Documents Reviewed

All four prior phase reports; `api-authentication.md`, `api-users-and-roles.md`,
`api-organizations.md`; `frontend-mock-inventory.md`, `domain-models.md`,
`service-contracts.md`, `business-rules.md`, `routes-and-authorization.md`,
`frontend-backend-replacement-map.md`, `risks-and-open-decisions.md`,
`database-schema.md`, `domain-model-and-state-machines.md`, `rest-api-design.md`,
`dto-catalogue.md`, `security-and-authentication.md`, `transactions-and-integrity.md`,
`error-contract.md`, `architecture-decisions.md`, `claude.md`. Backend
`auth/**`/`users/**`/`organizations/**`/`common/security/**`/`common/exception/**` and
existing migrations were read before writing any new code; frontend
`features/actions/**`, `organizer/services/organizerActions.service.js`,
`organizer/stores/**`, `organizer/views/**`, `admin/services/actionModeration.service.js`,
`admin/stores/**`, `admin/views/AdminActionsView.vue`, `admin/mocks/organizations.*`,
`participation/**`, `attendance/**`, `reports/**`, `constants/actionCategories.js`,
`services/**`, `router/**` were all read before any mock was touched.

## Database and Flyway Changes

`V3__actions_schema.sql` (new, does not modify V1/V2): `actions` table (FK
`organization_id → organizations.id ON DELETE CASCADE`, CHECK constraints for
category/urgency/lifecycle status/capacity/coordinates-both-or-neither, indexes on
organization_id/lifecycle_status/category/start_at), `action_moderation` (PK=FK,
1:1), `action_moderation_history` (append-only), and the `v_public_actions` VIEW
(ADR-13's single authoritative public-visibility policy).

## Entities and Enums Created

`Action`, `ActionModeration`, `ActionModerationHistory`, `PublicActionView`
(`@Subselect` read-only projection of the view); `ActionCategory`, `ActionLifecycleStatus`,
`ActionUrgency`, `ActionModerationStatus`, `ActionDisplayStatus` (computed-only).
`organizations.entity.OrganizationCategory` was deleted and consolidated into
`ActionCategory` (Organizations reuses the Actions category vocabulary, per the
approved architecture).

## Backend Endpoints Implemented

`GET /actions`, `GET /actions/{id}` (public); `GET/POST /organizer/actions`,
`GET/PATCH /organizer/actions/{id}`, `POST /organizer/actions/{id}/status`
(`ORGANIZER`, owner-scoped); `GET /admin/actions`, `GET/PATCH /admin/actions/{id}`,
`POST /admin/actions/{id}/moderation`, `POST /admin/actions/{id}/status`
(`ADMINISTRATOR`). No DELETE endpoint — the approved `rest-api-design.md` has none;
deletion is represented only via the `CANCELLED` lifecycle transition.

## Action Lifecycle

`DRAFT → {PUBLISHED, CANCELLED}`, `PUBLISHED → {CLOSED, CANCELLED}`, `CLOSED →
{PUBLISHED}` (only if `startAt` is still in the future), `CANCELLED` terminal. Shared
between the organizer and admin transition endpoints via one
`OrganizerActionServiceImpl.applyLifecycleTransition` implementation.

## Moderation Lifecycle

`PENDING_REVIEW` (created eagerly, ADR-7) → `APPROVED`/`REJECTED` (reason required);
`APPROVED ↔ HIDDEN`. Approve/reject outside `PENDING_REVIEW` →
`action.moderationNotPending`; every other illegal transition →
`action.invalidTransition`. Every transition is appended to
`action_moderation_history`.

## Public Discovery

`v_public_actions` requires lifecycle `PUBLISHED`/`CLOSED` AND moderation `APPROVED`
AND organization `APPROVED`, enforced by one MySQL VIEW, read exclusively through
`PublicActionRepository`/`PublicActionView` — never re-derived elsewhere. Unknown or
not-visible ids both 404 (never 403).

## Organizer CRUD

Full create/read/update + lifecycle transition, scoped to the caller's own
organization (derived from the bearer token, never a client-supplied id). Foreign-owned
or unknown action ids 404 (not 403). Capacity can never be edited below the confirmed
count (structurally unreachable this phase — `confirmedCount` is hardcoded `0` until
Participation exists, but the check is already wired for when it does).

## Organization Gate

Ported verbatim from the mock: a `SUSPENDED` organization blocks any create/edit/status
change; a non-`APPROVED` organization additionally blocks *publishing* specifically.

## Maps and Location

Coordinates optional, nullable, CHECK both-or-neither. No paid geocoding/Maps API
calls anywhere in the backend. The existing free Leaflet + OpenStreetMap stack
(`frontend/src/config/map`) is unchanged.

## Directions

Generated entirely client-side by the pre-existing `buildDirectionsUrl()`
(`features/map/utils/externalDirections.js`) — a key-less Google Maps web URL. No
backend involvement, no stored URL, matching the task's explicit constraint.

## Capacity Temporary Behavior

`registeredCount` is always `0` this phase — documented explicitly in
`api-actions.md`. `status` can therefore never resolve to `FULL` until the
Participation phase lands.

## Organization Relationship

`actions.organization_id` FK (ADR-4 — deliberately not `organizer_id`, correcting the
mock). One organization has many actions; every action has exactly one owning
organization.

## Organizer Demotion Cascade

`OrganizerDemotionServiceImpl.demote()` now counts the organization's actions *before*
deleting them, then proceeds with the organization delete/role reset/token revocation
exactly as before. `OrganizerDemotionResponse.actionsRemoved` is a real, non-zero count
(verified via cascade test: 3 actions created → demote → `actionsRemoved == 3`,
actions table empty, no orphan moderation rows).

## Backend Files Created

The full `actions/{entity,dto,repository,exception,mapper,service,service.impl,
controller}` package (52 files — enumerated in full in the terminal transcript);
`common/persistence/StringListJsonConverter.java`;
`db/migration/V3__actions_schema.sql`;
`test/.../actions/controller/ActionsIntegrationTest.java`,
`test/.../actions/service/impl/{OrganizerActionServiceImplTest,AdminActionServiceImplTest}.java`.

## Backend Files Modified

`common/exception/GlobalExceptionHandler.java` (added the missing
`OptimisticLockingFailureException` → `common.staleWrite` 409 handler — a pre-existing
gap affecting User/Organization/Action alike, fixed now since Actions' own test
coverage required it); `common/security/SecurityConfig.java` (public paths for
`/actions/**`); `organizations/entity/Organization.java` +
`OrganizationApplicationRequest.java`/`UpdateOrganizationRequest.java`/
`OrganizationResponse.java`/`OrganizationFieldApplier.java` (category type
consolidation); `organizations/dto/OrganizerDemotionResponse.java` (Javadoc);
`organizations/service/impl/OrganizerDemotionServiceImpl.java` (real cascade);
`organizations/entity/OrganizationCategory.java` (deleted);
`OrganizerDemotionServiceImplTest.java`/`OrganizationServiceImplTest.java`/
`OrganizationsIntegrationTest.java` (updated for the category rename / cascade count).

## Frontend Files Created

`services/normalizeApiAction.js` — the single place Action enum casing and UTC↔zoned
wall-clock date/time conversion happen, for all three consumers (public/organizer/admin).

## Frontend Files Modified

`features/actions/services/actions.service.js`,
`features/organizer/services/organizerActions.service.js`,
`features/organizer/stores/organizer.store.js`,
`features/admin/services/actionModeration.service.js`,
`features/admin/stores/adminActions.store.js` — all now call the real backend; none
take a client-supplied organizer/admin id. No view/component template was changed.

## Mock Files Retained

`features/actions/mocks/actions.mock.js`, `features/organizer/mocks/organizerActions.storage.js`,
`features/admin/mocks/actionModeration.storage.js`, `features/actions/utils/actionVisibility.js`,
`features/admin/mocks/organizations.mock.js`/`organizations.storage.js` — **all still
have live consumers outside the Actions domain**: `features/attendance/services/attendance.service.js`
and `features/admin/services/reports.service.js` both still call `getMergedActions()`;
`attendance.service.js` and `features/admin/views/AdminOrganizationsView.vue` both
still call `isActionPubliclyVisible()` (which itself depends on
`organizations.storage.js`'s `getOrganizationStatus`). Since Attendance/Reports and
that Organizations-admin view are out of scope this phase, none of this chain could be
removed without breaking a live, in-scope-elsewhere feature.

## Mock Files Removed

None. Every previously-hoped-for "zero consumers" file (see Risk/Open-Decisions
notes from the Organizations phase) still has at least one real consumer once
Attendance/Reports/AdminOrganizationsView are accounted for — see above. The Actions
domain's *own* services (`actions.service.js`, `organizerActions.service.js`,
`actionModeration.service.js`) no longer import any mock at all — that seam is closed;
the shared mock files themselves simply can't be deleted yet.

## Mixed Mock/API Boundary

Actions (public/organizer/admin CRUD, lifecycle, moderation) — **real API**.
Participation, Attendance, QR, Reports, Admin Activity — **mock**, unchanged.
`getOrganizerActionParticipants()` bridges the two deliberately: it verifies real
ownership against the real `GET /organizer/actions/{id}` first, then falls through to
the still-mocked Participation lookup (which returns an empty list for every real
action id, since no mock participation record references one — correct, not broken).
`admin/services/adminUsers... getAllUsers()` (used by `AdminActionsView.vue` to resolve
an organizer's display name) is itself still mocked (a pre-existing seam from the
Users & Roles phase, not touched here) — a real action's `organizerName` column will
show the "no linked owner" fallback until that seam closes too; this is a display-only
gap, not a functional one.

## Security Verification

Every organizer/admin endpoint requires the correct role via `@PreAuthorize`;
`/actions/**` is the only Actions path in `SecurityConfig`'s public allowlist. Ownership
is always derived from the bearer token, never a client-supplied id (verified by test:
`organizerCannotManageAnotherOrganizationsAction` → 404). No MODERATOR role exists
anywhere in the enums, transition tables, or `@PreAuthorize` expressions.

## Backend Build and Tests

`./mvnw clean verify` (real MySQL, no H2): **172/172 tests pass**, build succeeds.
This phase added 42 tests (25 real-MySQL integration + 17 unit) covering public
discovery, organizer CRUD/lifecycle/ownership/validation/optimistic-locking, admin
moderation/lifecycle, and the demotion cascade (real count, no orphans, role reset,
tokens revoked).

## Frontend Lint and Build

`npm run lint` — clean. `npm run build` — succeeds, no errors or warnings.

## Manual End-to-End Verification

Ran the backend against the real local `onehelp` MySQL database and the frontend dev
server together. **Public discovery/details/map/category-filter/404 were verified live
in-browser** — real data rendered correctly (Greek localization, timezone-correct
date/time, map marker, organization details, directions link, category deep link,
unknown-id 404 page) — one bug was found and fixed this way (see below).

**Organizer and admin flows were verified via direct API calls (curl) against the same
running backend, not a live browser click-through** — the browser automation tool
began failing with a `Cannot access a chrome-extension:// URL of different extension`
error partway through this session (unrelated to the app itself; looked like another
browser extension interfering) and did not reliably recover after a tab restart. Every
organizer/admin endpoint (create, publish, invalid-transition rejection, admin
approve/edit/lifecycle-change) was exercised end-to-end through the real API and
produced correct results, including the newly-added `organizationSummary`/`organizer`
fields resolving correctly. Recommend a follow-up manual browser pass through the
organizer dashboard/form and admin actions view before considering this fully closed.

## MySQL Verification

Confirmed directly against the dev database: action rows persist with correct
`organization_id`, coordinates, and bilingual columns; `v_public_actions` correctly
excludes draft/pending-review/suspended-organization rows and includes
published+approved+approved-organization rows; `action_moderation_history` rows are
appended on every moderation transition; demotion cascade leaves no orphaned
`action_moderation`/`action_moderation_history` rows (FK `ON DELETE CASCADE`). Test
fixtures created during manual verification were cleaned up afterward.

## Bugs Found

1. `ActionSummaryResponse` (the pre-existing, approved DTO) had no `latitude`/
   `longitude`/`description` — the public Map view plots every list row as a marker,
   and every list card renders a short description; both would have silently
   regressed. 2. `OrganizerActionResponse` had no way to identify which organization/
   organizer an action belonged to — harmless for the organizer's own view, but
   `GET /admin/actions` reuses this same shape across every organization's actions,
   so the admin UI's "which org/who" columns would have rendered nothing. 3.
   `ActionDetailsResponse` has no `organizationSummary` (only the fuller
   `organizationDetails`), so the frontend's shared summary-then-details normalizer
   left the action-details page's "Organizer" line blank. 4. A test authored against a
   Greek search query manually `URLEncoder.encode()`'d the string before handing it to
   `TestRestTemplate`, which then re-encoded it — the established pattern in this
   codebase's other integration tests passes raw (unencoded) text.
5. `GlobalExceptionHandler` had no handler for `OptimisticLockingFailureException`
   anywhere in the codebase (pre-existing gap spanning User/Organization/Action) —
   every real concurrent-edit conflict was silently returning a raw 500 instead of the
   documented `common.staleWrite` 409.

## Fixes Applied

1. Added `latitude`/`longitude`/`description` to `ActionSummaryResponse` (and
   `ActionMapper.toSummary`), documented in `dto-catalogue.md` as a deliberate
   post-review addition — all three fields are already public on
   `ActionDetailsResponse`, so this is not a new disclosure. 2. Added
   `organizationSummary`/`organizer` to `OrganizerActionResponse` (and
   `ActionMapper.toOrganizerResponse`, injecting `UserRepository`/`UserMapper`),
   mirroring how `OrganizationResponse` already resolves its own `organizer`. 3. Fixed
   `normalizeApiActionDetails()` to re-derive the flat `organization` display string
   from `organizationDetails.name` instead of the (absent, on this response)
   `organizationSummary`. 4. Removed the manual `URLEncoder.encode()` call from the
   search test, passing raw text like the codebase's other tests. 5. Added
   `@ExceptionHandler(OptimisticLockingFailureException.class)` → 409
   `common.staleWrite` to `GlobalExceptionHandler`, and added a two-thread concurrent
   PATCH test proving it (`concurrentEditsProduceAStaleWriteConflict`).

## Remaining TODO

- A live browser click-through of the organizer dashboard/create/edit/transition
  flows and the admin actions view, once the browser automation tool issue clears —
  covered by curl-based verification for now, not by an actual rendered UI.
- `admin/services/auth... getAllUsers()` remains mocked, so the admin actions list's
  "organizer name" column will show a fallback for real actions until the Users & Roles
  domain's own admin-facing user lookup is fully backend-integrated (pre-existing gap,
  not introduced this phase).
- Everything explicitly out of scope this phase (Participation, Attendance, QR,
  Reports, Admin Activity persistence) is unchanged and still mocked.

## Suggested Next Feature

OneHelp Participation Backend — Join, Cancel, Capacity Locking, My Actions, Organizer
Participant Visibility & Incremental Frontend Integration
