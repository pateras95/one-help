# API Integration Report — Actions

Describes the final, implemented backend/frontend contract for the Actions domain —
public discovery, organizer CRUD/lifecycle, admin moderation, maps, and directions.
This document describes what was actually built, not a proposal; see
`docs/reports/2026-08-07-actions-backend-integration.md` for the phase report (files
touched, tests, verification) and `docs/backend-architecture/architecture-decisions.md`
(ADR-4, ADR-5, ADR-7, ADR-9, ADR-13) for the design decisions this implementation
follows.

---

## Domain overview

Every `Action` belongs to exactly one `Organization` (FK `organization_id`, ADR-4 —
deliberately not `organizer_id`, correcting the mock's own field name). An organizer
manages only their own organization's actions; an admin moderates every organization's
actions but never becomes an owner; there is no MODERATOR role and no
multiple-organizers-per-organization concept.

Three states track different things and are never conflated:
- **Lifecycle** (`ActionLifecycleStatus`, organizer-managed): `DRAFT` → `PUBLISHED` ↔
  `CLOSED`; either → `CANCELLED` (terminal).
- **Moderation** (`ActionModerationStatus`, admin-managed): `PENDING_REVIEW` →
  `APPROVED`/`REJECTED`; `APPROVED` ↔ `HIDDEN`. Created eagerly (always
  `PENDING_REVIEW`) the moment an action is created (ADR-7) — an action is never
  without a moderation row.
- **Organization approval** (`OrganizationStatus`, from the Organizations phase):
  `APPROVED` is required for public visibility; `SUSPENDED` blocks all new
  create/publish activity.

Public visibility (ADR-13) requires **all three** to align — see `v_public_actions`
below.

## Database tables

**`actions`** — see `backend/src/main/resources/db/migration/V3__actions_schema.sql`
for exact DDL. Key columns: `id`, `organization_id` (FK → `organizations.id ON DELETE
CASCADE`), `category`, bilingual `title_el/en`, `description_el/en`,
`location_name_el/en`, `municipality_el/en`, `latitude`/`longitude` (nullable, CHECK
both-or-neither), `start_at`/`end_at` (UTC `Instant`), `timezone` (default
`Europe/Athens`), `capacity`, `urgency`, `required_equipment_el/en` (JSON columns via
`StringListJsonConverter`), `lifecycle_status`, `created_at`/`updated_at`/`version`.

**`action_moderation`** — 1:1 child, `action_id` is both PK and FK (ADR-7, no separate
surrogate id). `status`, `reason` (CHECK: required when `status = REJECTED`),
`reviewed_at`, `reviewed_by`, `updated_at`.

**`action_moderation_history`** — append-only audit trail: `id`, `action_id`,
`from_status`, `to_status`, `reason`, `changed_by`, `changed_at`. Never updated or
deleted, only inserted.

**`v_public_actions`** (VIEW, ADR-13) — `SELECT a.* FROM actions a JOIN
action_moderation am ON am.action_id = a.id JOIN organizations o ON o.id =
a.organization_id WHERE a.lifecycle_status IN ('PUBLISHED','CLOSED') AND am.status =
'APPROVED' AND o.status = 'APPROVED'`. The single authoritative public-visibility
policy — every public read goes through this view (via the read-only
`PublicActionView` JPA entity), never re-derived elsewhere.

No migration touches `V1`/`V2`. `organizations.categories` (from the Organizations
phase) was repointed to this domain's `ActionCategory` enum — see "Category
consolidation" below.

## Entity relationships

```
Organization (1) ──── has (0..N) ──── Action
Action (1) ──── has (1, PK=FK) ──── ActionModeration
Action (1) ──── has (0..N) ──── ActionModerationHistory
```

`Action.organizationId` is a raw `UUID` field (not a JPA relationship), mirroring
`Organization.organizerUserId`'s established pattern — resolved into
`OrganizationSummaryRef`/`OrganizationPublicSummary`/`UserSummaryResponse` only at the
DTO-mapping layer (`ActionMapper`), never returned as a bare id.

## Category consolidation

`organizations.entity.OrganizationCategory` was deleted and replaced by
`actions.entity.ActionCategory` (`EMERGENCY`, `HEALTH`, `ENVIRONMENT`, `SOCIAL`,
`ANIMALS`) — the approved architecture states Organizations reuses the Actions
category vocabulary, not the reverse. `Organization.categories` now types against
`ActionCategory`.

## Endpoints

| Method | Path | Auth | Request | Response | Notes |
|---|---|---|---|---|---|
| GET | `/actions` | none | `category`, `search`, `datePreset`\|`dateFrom`/`dateTo`, `page`, `size`, `sort` | `PageResponse<ActionSummaryResponse>` | size capped at 100 |
| GET | `/actions/{id}` | none | — | `ActionDetailsResponse` \| 404 | 404 for unknown or not-visible (ADR-13) |
| GET | `/organizer/actions` | ORGANIZER | `status`, `page`, `size` | `PageResponse<OrganizerActionResponse>` | own organization only |
| POST | `/organizer/actions` | ORGANIZER | `ActionCreateRequest` | `OrganizerActionResponse` | 201; org gate applies |
| GET | `/organizer/actions/{id}` | ORGANIZER (owner) | — | `OrganizerActionResponse` \| 404 | 404 not 403 for foreign-owned |
| PATCH | `/organizer/actions/{id}` | ORGANIZER (owner) | `ActionUpdateRequest` | `OrganizerActionResponse` | capacity floor enforced |
| POST | `/organizer/actions/{id}/status` | ORGANIZER (owner) | `ActionTransitionRequest` | `OrganizerActionResponse` | transition table + past-date republish guard |
| GET | `/admin/actions` | ADMINISTRATOR | `moderationStatus`, `lifecycleStatus`, `search`, `page`, `size` | `PageResponse<OrganizerActionResponse>` | across every organization |
| GET | `/admin/actions/{id}` | ADMINISTRATOR | — | `OrganizerActionResponse` \| 404 | |
| PATCH | `/admin/actions/{id}` | ADMINISTRATOR | `ActionUpdateRequest` | `OrganizerActionResponse` | no organization gate (matches mock) |
| POST | `/admin/actions/{id}/moderation` | ADMINISTRATOR | `ModerationTransitionRequest` | `OrganizerActionResponse` | writes `action_moderation_history` |
| POST | `/admin/actions/{id}/status` | ADMINISTRATOR | `ActionTransitionRequest` | `OrganizerActionResponse` | shares `applyLifecycleTransition` with the organizer path |

There is deliberately **no DELETE endpoint** — the approved `rest-api-design.md` has
none; deletion is represented only via the `CANCELLED` lifecycle transition.

## DTO additions beyond the original architecture-design pass

Two additions were made during implementation, after comparing the already-approved
`dto-catalogue.md` against the actual frontend it must serve. Both are documented in
`dto-catalogue.md` itself; summarized here:

1. **`ActionSummaryResponse`** gained `latitude`/`longitude` and `description`. The
   original design scoped the public list response to fields with no map/description
   use; but the pre-existing Map view plots every list row as a marker, and every list
   card renders a short description — both fields are already public on
   `ActionDetailsResponse`, so including them on the summary is not a new disclosure,
   only a fix for what would otherwise have been a silent UI regression against the
   "preserve exact current map + list UI" requirement.
2. **`OrganizerActionResponse`** gained `organizationSummary` and `organizer`
   (`UserSummaryResponse`). Redundant for the organizer's own view, but this same
   response shape is also what `GET /admin/actions` returns across *every*
   organization's actions — without these two fields the admin has no way to tell
   whose action they are looking at. Mirrors how `OrganizationResponse` already
   resolves its own `organizer: UserSummaryResponse` for the identical reason.

## Moderation lifecycle

| From | To | Actor | Trigger |
|---|---|---|---|
| *(none)* | `PENDING_REVIEW` | system | created eagerly at action-creation time |
| `PENDING_REVIEW` | `APPROVED` | administrator | `POST /admin/actions/{id}/moderation` |
| `PENDING_REVIEW` | `REJECTED` | administrator | same — reason required |
| `APPROVED` | `HIDDEN` | administrator | same |
| `HIDDEN` | `APPROVED` | administrator | same (restore) |

Approve/reject attempted outside `PENDING_REVIEW` → `action.moderationNotPending`
(400). Every other illegal transition (hide-from-non-approved, anything targeting
`PENDING_REVIEW`, anything from terminal `REJECTED`) → `action.invalidTransition`
(400).

## Organization gate (organizer mutations)

Ported verbatim from the mock's `checkOrganizationGate`: `SUSPENDED` blocks any
create/edit/status-change outright (`action.organizationSuspended`, 403); a
non-`APPROVED` organization additionally blocks *publishing* specifically
(`action.organizationNotApproved`, 403). The second check is largely defensive in
practice — an `ORGANIZER`'s organization is always `APPROVED` or `SUSPENDED` under the
established role/organization coupling, never `PENDING`/`REJECTED` — but is kept for
parity with the mock and forward compatibility.

## Maps, location, and directions

Coordinates are optional (`latitude`/`longitude` nullable, CHECK both-or-neither). No
paid geocoding or Maps API is called from the backend — the free Leaflet + OpenStreetMap
stack (`frontend/src/config/map`) is unchanged. "Directions" is generated entirely
client-side by the pre-existing `buildDirectionsUrl()`
(`features/map/utils/externalDirections.js`), which opens a key-less
`https://www.google.com/maps/dir/?api=1&destination=...` URL — the backend never
generates, calls, or stores this URL.

## Capacity (real, since the Participation phase)

`registeredCount` is now a live `COUNT(*)` over `CONFIRMED` rows in the
`participations` table (`ParticipationRepository.countByActionIdAndStatus`) —
computed by `ActionMapper` for every response shape (public summary/details,
organizer, admin — all reuse the one mapper). No denormalized counter column
exists (ADR-5). `status` (`ActionDisplayStatus`) can now actually resolve to
`FULL`: `registeredCount >= capacity`. Verified: 1/2 → `OPEN`, 2/2 → `FULL`,
cancel one → 1/2 → `OPEN` again.

`OrganizerActionServiceImpl.requireCapacityNotBelowConfirmed` similarly now
queries the real confirmed count — `action.capacityBelowConfirmed` (409) is a real,
reachable rejection when an organizer tries to lower capacity below the actual
number of confirmed participants.

See `docs/backend-discovery/api-participation.md` for the full Participation
contract (join/cancel, capacity locking, My Actions, organizer participant list).

## Action public-visibility UX investigation (2026-08-09)

A user report ("an organizer publishes an action but it never appears publicly")
was investigated. The public-visibility rule itself (`v_public_actions`: lifecycle
`PUBLISHED`/`CLOSED` + moderation `APPROVED` + organization `APPROVED`) was
verified correct against the real database, the query/view, and the existing
`ActionsIntegrationTest` suite — no backend bug was found (case B from the
investigation brief was ruled out).

The actual cause was a **frontend UX gap** (case A: expected behavior, missing
feedback): `OrganizerActionCard.vue` and `OrganizerActionDetailsView.vue` derived
their "visibility" display purely from `lifecycleStatus` (organizer-managed),
never from `moderationStatus` (admin-managed) or the owning organization's status.
An organizer publishing an action (`lifecycleStatus = PUBLISHED`) saw a "Δημόσια
ορατή"/"Visible publicly"-style badge immediately, even though the action was
still `PENDING_REVIEW` and therefore not actually visible to anyone — the backend
was correctly withholding it the entire time.

Fixed by adding `frontend/src/features/organizer/utils/organizerVisibilityState.js`
(`computeOrganizerVisibilityState`), which folds `lifecycleStatus` +
`moderationStatus` into one of seven states — `draft`, `pendingReview`, `visible`,
`rejected`, `hidden`, `closed`, `cancelled` — and wiring both the organizer action
card and the action details page to show it as a distinct, correctly-colored badge
alongside the existing lifecycle badge, with explanatory copy (Greek and English)
for every non-obvious state, e.g. pending review: *"Η δράση έχει υποβληθεί για
δημοσίευση και θα εμφανιστεί δημόσια μόλις εγκριθεί από διαχειριστή."* No
visibility rule was weakened; no new persisted visibility boolean was added — the
frontend derives the state purely from existing API fields. See
`docs/reports/2026-08-09-participation-backend-integration.md` for the full
before/after verification.

## Organizer demotion cascade

`OrganizerDemotionServiceImpl.demote()` computes `actionsRemoved =
actionRepository.countByOrganizationId(...)` **before** calling
`actionRepository.deleteByOrganizationId(...)` (the count would be lost after), then
proceeds with the organization delete/role reset/token revocation exactly as before.
`OrganizerDemotionResponse.actionsRemoved` is a real, non-zero count when the
organization owned actions. Moderation rows and history are removed by the FK's
`ON DELETE CASCADE`, not application code.

**Extended in the Participation phase**: before the action count/delete above, the
organization's own action ids are now used to explicitly delete their dependent
`participations` rows first (`ParticipationRepository.deleteByActionIdIn`) — see
`docs/backend-discovery/api-participation.md` § Organizer demotion cascade for why
this is an explicit delete rather than an FK cascade, and how unrelated volunteer
participation history in other organizations' actions is guaranteed untouched.

## Error codes (new this phase)

| Code | Status | Meaning |
|---|---|---|
| `action.notFound` | 404 | Unknown action, or not owned by the caller (never a separate "not owner" code) |
| `action.organizationSuspended` | 403 | Organization is suspended |
| `action.organizationNotApproved` | 403 | Publishing while organization isn't approved |
| `action.invalidTransition` | 400 | Illegal lifecycle or moderation transition |
| `action.invalidDateRange` | 422 | `endAt` ≤ `startAt` |
| `action.actionDateInPast` | 400 | Republishing with a past `startAt` |
| `action.invalidCoordinates` | 422 | Only one of `latitude`/`longitude` set |
| `action.capacityBelowConfirmed` | 409 | Capacity edited below confirmed participants |
| `action.moderationNotPending` | 400 | Approve/reject outside `PENDING_REVIEW` |
| `action.rejectionReasonRequired` | 422 | Reject without a reason |

Also fixed this phase (not new to Actions, but discovered while implementing it):
`common.staleWrite` (409) is now returned for every `OptimisticLockingFailureException`
across the whole codebase — previously unhandled, silently falling through to a raw
500 for User/Organization/Action alike.

## Frontend integration

`features/actions/services/actions.service.js`,
`features/organizer/services/organizerActions.service.js`, and
`features/admin/services/actionModeration.service.js` all call the real backend now,
none of them take a client-supplied organizer/admin id (the backend always derives the
caller from the bearer token). `services/normalizeApiAction.js` is the single place
enum casing (`UPPER_SNAKE_CASE` ↔ lowercase/camelCase ids) and UTC↔zoned-local
date/time conversion happen, mirroring `normalizeApiOrganization.js`'s established
role.

**Participation is now real** (`docs/backend-discovery/api-participation.md`) —
`getOrganizerActionParticipants` calls the real
`GET /organizer/actions/{id}/participants` endpoint, and every
`registeredCount`/`FULL` display across public/organizer/admin views reflects real
confirmed participations.

**Attendance & QR check-in are now real too** (`docs/backend-discovery/api-attendance-and-qr.md`)
— this does not change any Action response DTO directly (`ActionSummaryResponse`/
`ActionDetailsResponse`/`OrganizerActionResponse` are all unchanged); attendance
state is surfaced instead through `MyActionResponse.attendance`/
`OrganizerParticipantResponse.attendance` in the Participation domain. Reports/Admin
Activity remain on their existing mocks — that backend domain is still explicitly
out of scope.
