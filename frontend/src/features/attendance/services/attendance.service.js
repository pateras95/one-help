import { httpClient, extractApiError } from '@/services/http'
import { normalizeApiActionSummary } from '@/services/normalizeApiAction'
import { normalizeApiAttendance } from '@/services/normalizeApiAttendance'
import { ATTENDANCE_ERROR } from '../utils/attendanceErrors'

/**
 * Real backend calls (`POST /attendance/check-in/qr`, `POST /attendance/check-in/manual`,
 * `POST /attendance/{id}/check-out`, `GET/POST /organizer/actions/{id}/qr-token`,
 * `POST /attendance/validate-token`, `GET /organizer/actions/{id}/attendance`,
 * `GET /attendance/me` — docs/backend-discovery/api-attendance-and-qr.md). Unlike the
 * mock this replaces, `organizerId`/`userId` parameters kept on some functions here
 * exist only for call-site compatibility with `attendance.store.js` — the backend
 * always derives the caller's own identity from the bearer token and never accepts
 * either as a request field (the same pattern `participation.service.js`'s
 * `getParticipation(_userId, actionId)` already established).
 *
 * `checkInManually` takes a real `participationId` directly — the backend resolves
 * ownership itself (`ParticipationRepository.findById` + an authenticated-organizer
 * ownership check), closing the `getParticipationById` seam that used to live in
 * `participation.service.js` entirely; nothing here needs a participation lookup of
 * its own anymore.
 */

const CODE_MAP = {
  'attendance.invalidRequest': ATTENDANCE_ERROR.INVALID_REQUEST,
  'attendance.notOwner': ATTENDANCE_ERROR.NOT_OWNER,
  'attendance.participationNotFound': ATTENDANCE_ERROR.PARTICIPATION_NOT_FOUND,
  'attendance.notConfirmed': ATTENDANCE_ERROR.NOT_CONFIRMED,
  'attendance.actionNotJoinable': ATTENDANCE_ERROR.ACTION_NOT_JOINABLE,
  'attendance.alreadyCheckedIn': ATTENDANCE_ERROR.ALREADY_CHECKED_IN,
  'attendance.notCheckedIn': ATTENDANCE_ERROR.NOT_CHECKED_IN,
  'attendance.invalidToken': ATTENDANCE_ERROR.INVALID_TOKEN,
  'attendance.expiredToken': ATTENDANCE_ERROR.EXPIRED_TOKEN,
  'attendance.outsideCheckInWindow': ATTENDANCE_ERROR.OUTSIDE_CHECK_IN_WINDOW,
  'validation.failed': ATTENDANCE_ERROR.INVALID_REQUEST
}

function toDomainError(axiosError) {
  const apiError = extractApiError(axiosError)
  const error = new Error(CODE_MAP[apiError.code] ?? apiError.code)
  error.code = apiError.code
  error.status = apiError.status
  return error
}

/**
 * All attendance records for an action (organizer's own action only).
 *
 * @param {string} actionId
 * @returns {Promise<Array<Object>>}
 */
export async function getActionAttendance(actionId) {
  try {
    const { data } = await httpClient.get(`/organizer/actions/${actionId}/attendance?size=100`)
    return data.content.map(normalizeApiAttendance)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * The caller's own attendance history, across every action.
 *
 * @returns {Promise<Array<Object>>}
 */
export async function getUserAttendance() {
  try {
    const { data } = await httpClient.get('/attendance/me?size=100')
    return data.content.map(normalizeApiAttendance)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Self-service check-in via a scanned/entered QR token — the backend validates the
 * token's signature/expiry/current-ness/owning-organizer match server-side (ADR-6);
 * a forged or stale token is indistinguishable from any other invalid one.
 *
 * @param {Object} params
 * @param {string} params.token
 * @returns {Promise<Object>}
 */
export async function checkInByQr({ token }) {
  try {
    const { data } = await httpClient.post('/attendance/check-in/qr', { token })
    return normalizeApiAttendance(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Organizer-recorded check-in for one of their own participants.
 *
 * @param {string} _organizerId
 * @param {string} participationId
 * @returns {Promise<Object>}
 */
export async function checkInManually(_organizerId, participationId) {
  try {
    const { data } = await httpClient.post('/attendance/check-in/manual', { participationId })
    return normalizeApiAttendance(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * @param {string} _organizerId
 * @param {string} attendanceId
 * @returns {Promise<Object>}
 */
export async function checkOut(_organizerId, attendanceId) {
  try {
    const { data } = await httpClient.post(`/attendance/${attendanceId}/check-out`)
    return normalizeApiAttendance(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * The action's current QR session, if one exists and hasn't expired. The backend
 * never persists the raw signed token (nothing to leak from a database dump), so this
 * always resolves to `null` in practice — callers already treat that the same as "no
 * active session yet" and fall back to generating a fresh one, which is always safe
 * (regeneration always supersedes, ADR-6).
 *
 * @param {string} _organizerId
 * @param {string} actionId
 * @returns {Promise<Object|null>}
 */
export async function getActiveCheckInSession(_organizerId, actionId) {
  try {
    const { data } = await httpClient.get(`/organizer/actions/${actionId}/qr-token`)
    return data
  } catch (err) {
    const apiError = extractApiError(err)
    if (apiError.code === 'attendance.qrSessionNotFound') return null
    throw toDomainError(err)
  }
}

/**
 * Issues a brand-new QR session/token for an action, replacing any previous one
 * (used for both the initial screen load and "regenerate").
 *
 * @param {string} _organizerId
 * @param {string} actionId
 * @returns {Promise<Object>}
 */
export async function generateCheckInSession(_organizerId, actionId) {
  try {
    const { data } = await httpClient.post(`/organizer/actions/${actionId}/qr-token`)
    return data
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Resolves a scanned/entered token to its action without performing the check-in
 * itself — used to show "you're about to check into X" before the volunteer confirms.
 *
 * @param {string} token
 * @param {'el'|'en'} [lang]
 * @returns {Promise<{action: Object}>}
 */
export async function validateCheckInToken(token, lang = 'el') {
  try {
    const { data } = await httpClient.post('/attendance/validate-token', { token })
    return { action: normalizeApiActionSummary(data.action, lang) }
  } catch (err) {
    throw toDomainError(err)
  }
}
