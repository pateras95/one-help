import { normalizeApiActionSummary } from './normalizeApiAction'

/**
 * Backend `ParticipationStatus` (`CONFIRMED`/`CANCELLED`) <-> this feature's own
 * lowercase ids (`participationStatus.js`'s `PARTICIPATION_STATUS`, unchanged since
 * the mock phase so every existing component keeps working unmodified).
 */
function apiStatusToId(status) {
  return status ? status.toLowerCase() : status
}

/**
 * Maps a `ParticipationResponse` onto the shape the mock's own records used —
 * `{id, actionId, status, joinedAt, cancelledAt}`. `userId` is deliberately never
 * part of the real response (sensitivity: self — a volunteer only ever sees their
 * own participation), so callers that need it already know it themselves (the
 * current authenticated user).
 *
 * @param {Object} data
 * @returns {Object}
 */
export function normalizeApiParticipation(data) {
  return {
    id: data.id,
    actionId: data.actionId,
    status: apiStatusToId(data.status),
    joinedAt: data.joinedAt,
    cancelledAt: data.cancelledAt
  }
}

/**
 * Maps a `MyActionResponse` row (`GET /participations/me`) onto
 * `{participation, action}` — `action` already comes fully embedded from the
 * backend (dto-catalogue.md § MyActionResponse), so no second per-row Action-detail
 * call is ever needed here, unlike the mock's own `MyActionsView.vue`.
 *
 * @param {Object} data
 * @param {'el'|'en'} lang
 * @returns {{participation: Object, action: Object|null}}
 */
export function normalizeApiMyAction(data, lang) {
  return {
    participation: normalizeApiParticipation(data.participation),
    action: data.action ? normalizeApiActionSummary(data.action, lang) : null
  }
}

/**
 * Maps an `OrganizerParticipantResponse` row onto the exact shape
 * `OrganizerParticipantsView.vue` already expects (previously produced by joining
 * the mock's participation records with `auth.service.js`'s mock `getUserById`).
 *
 * @param {Object} data
 * @returns {Object}
 */
export function normalizeApiOrganizerParticipant(data) {
  return {
    id: data.participationId,
    userId: data.volunteer?.id ?? null,
    status: apiStatusToId(data.status),
    joinedAt: data.joinedAt,
    cancelledAt: data.cancelledAt,
    firstName: data.volunteer?.firstName ?? null,
    lastName: data.volunteer?.lastName ?? null,
    email: data.volunteer?.email ?? null,
    avatarInitials: data.volunteer?.avatarInitials ?? null
  }
}
