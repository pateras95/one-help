import { httpClient, extractApiError } from '@/services/http'
import { normalizeApiParticipation, normalizeApiMyAction } from '@/services/normalizeApiParticipation'
import { PARTICIPATION_ERROR } from '../utils/participationErrors'

/**
 * Real backend calls (`POST/DELETE /api/v1/actions/{id}/participate`,
 * `GET /api/v1/actions/{id}/participation`, `GET /api/v1/participations/me` —
 * docs/backend-discovery/api-participation.md). Unlike the mock this replaces, no
 * function here takes a `userId` — the backend always derives the caller's own
 * identity from the bearer token; the volunteer-only role check is enforced
 * server-side too (the mock never checked this at all).
 *
 * `getParticipationById(participationId)` has no real backend equivalent yet (there
 * is no `GET /participations/{id}` endpoint) — it's a temporary seam kept only for
 * `attendance.service.js`'s manual check-in path, which stays mocked until its own
 * backend phase. See docs/backend-discovery/api-participation.md § Attendance
 * boundary.
 */

const CODE_MAP = {
  'participation.actionNotFound': PARTICIPATION_ERROR.ACTION_NOT_FOUND,
  'participation.actionClosed': PARTICIPATION_ERROR.ACTION_CLOSED,
  'participation.actionFull': PARTICIPATION_ERROR.ACTION_FULL,
  'participation.alreadyJoined': PARTICIPATION_ERROR.ALREADY_JOINED,
  'participation.participationNotFound': PARTICIPATION_ERROR.PARTICIPATION_NOT_FOUND,
  'participation.actionNotModerated': PARTICIPATION_ERROR.ACTION_NOT_MODERATED,
  'participation.organizationNotApproved': PARTICIPATION_ERROR.ORGANIZATION_NOT_APPROVED,
  'validation.failed': PARTICIPATION_ERROR.INVALID_REQUEST
}

function toDomainError(axiosError) {
  const apiError = extractApiError(axiosError)
  const error = new Error(CODE_MAP[apiError.code] ?? apiError.code)
  error.code = apiError.code
  error.status = apiError.status
  return error
}

/**
 * Joins the given action as the currently authenticated volunteer.
 *
 * @param {string} actionId
 * @returns {Promise<Object>}
 */
export async function joinAction(actionId) {
  try {
    const { data } = await httpClient.post(`/actions/${actionId}/participate`)
    return normalizeApiParticipation(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Cancels the caller's own confirmed participation in an action (soft-cancel —
 * `status` flips to cancelled, the record is never deleted).
 *
 * @param {string} actionId
 * @returns {Promise<Object>}
 */
export async function cancelParticipation(actionId) {
  try {
    const { data } = await httpClient.delete(`/actions/${actionId}/participate`)
    return normalizeApiParticipation(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * The caller's own "current" participation for an action: the confirmed record if
 * one exists, otherwise their most recently cancelled one, otherwise `null`.
 *
 * The `userId` parameter is accepted only for backward compatibility with
 * `attendance.service.js`'s self-service QR check-in call site, which always
 * passes the currently authenticated user's own id anyway (the real endpoint has
 * no way to look up anyone else's participation regardless of what's passed here).
 *
 * @param {string} _userId
 * @param {string} actionId
 * @returns {Promise<Object|null>}
 */
export async function getParticipation(_userId, actionId) {
  try {
    const { data } = await httpClient.get(`/actions/${actionId}/participation`)
    return normalizeApiParticipation(data)
  } catch (err) {
    const apiError = extractApiError(err)
    if (apiError.code === 'participation.participationNotFound') return null
    throw toDomainError(err)
  }
}

/**
 * No real backend endpoint exists for this yet (participations are only ever
 * looked up by action, never by their own bare id) — kept as a documented stub,
 * still accepting a `participationId` for call-site compatibility, so
 * `attendance.service.js`'s manual check-in path (mocked, out of scope this phase)
 * degrades gracefully to "not found" for a real participation instead of crashing.
 *
 * @returns {Promise<null>}
 */
export async function getParticipationById() {
  return null
}

/**
 * Every participation the caller has ever had, each with its Action's real
 * summary already embedded by the backend — no second per-row Action-detail call.
 *
 * @param {'el'|'en'} [locale]
 * @returns {Promise<Array<{participation: Object, action: Object|null}>>}
 */
export async function getUserParticipations(locale = 'el') {
  try {
    const { data } = await httpClient.get('/participations/me?size=100')
    return data.content.map((entry) => normalizeApiMyAction(entry, locale))
  } catch (err) {
    throw toDomainError(err)
  }
}
