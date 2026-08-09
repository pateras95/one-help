import { httpClient, extractApiError } from '@/services/http'
import {
  normalizeApiOrganizerAction,
  toApiActionRequest,
  organizerStatusToApiLifecycle
} from '@/services/normalizeApiAction'
import { normalizeApiOrganizerParticipant } from '@/services/normalizeApiParticipation'
import { ORGANIZER_ACTION_ERROR } from '../utils/organizerActionErrors'

/**
 * Real backend calls (`GET/POST /api/v1/organizer/actions`, `PATCH .../{id}`,
 * `POST .../{id}/status`, `GET .../{id}/participants` —
 * docs/backend-discovery/api-actions.md, api-participation.md). Unlike the mock
 * this replaces, none of these take an `organizerId` parameter — the backend always
 * derives the caller's own organization from the bearer token, and a foreign-owned
 * action id 404s (never 403), matching `organizerApplication`'s established pattern.
 */

const CODE_MAP = {
  'action.notFound': ORGANIZER_ACTION_ERROR.ACTION_NOT_FOUND,
  'action.organizationSuspended': ORGANIZER_ACTION_ERROR.ORGANIZATION_SUSPENDED,
  'action.organizationNotApproved': ORGANIZER_ACTION_ERROR.ORGANIZATION_NOT_APPROVED,
  'action.invalidTransition': ORGANIZER_ACTION_ERROR.INVALID_TRANSITION,
  'action.actionDateInPast': ORGANIZER_ACTION_ERROR.ACTION_DATE_IN_PAST,
  'action.invalidCoordinates': ORGANIZER_ACTION_ERROR.INVALID_COORDINATES,
  'action.capacityBelowConfirmed': ORGANIZER_ACTION_ERROR.CAPACITY_BELOW_CONFIRMED,
  'action.invalidDateRange': ORGANIZER_ACTION_ERROR.INVALID_REQUEST,
  'validation.failed': ORGANIZER_ACTION_ERROR.INVALID_REQUEST
}

function toDomainError(axiosError) {
  const apiError = extractApiError(axiosError)
  const error = new Error(CODE_MAP[apiError.code] ?? apiError.code)
  error.code = apiError.code
  error.fieldErrors = apiError.fieldErrors
  error.status = apiError.status
  return error
}

/**
 * All actions owned by the current organizer's organization, raw bilingual records —
 * organizer views pick the active locale's text themselves.
 *
 * @returns {Promise<Array<Object>>}
 */
export async function getOrganizerActions() {
  try {
    const { data } = await httpClient.get('/organizer/actions?size=100')
    return data.content.map(normalizeApiOrganizerAction)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * @param {string} actionId
 * @returns {Promise<Object>}
 */
export async function getOrganizerActionById(actionId) {
  try {
    const { data } = await httpClient.get(`/organizer/actions/${actionId}`)
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * @param {Object} payload - Form payload; see `OrganizerActionForm.vue`.
 * @param {'draft'|'published'} payload.organizerStatus
 * @returns {Promise<Object>}
 */
export async function createOrganizerAction(payload) {
  try {
    const { data } = await httpClient.post('/organizer/actions', toApiActionRequest(payload))
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * @param {string} actionId
 * @param {Object} payload - Same shape as `createOrganizerAction`, minus `organizerStatus`.
 * @returns {Promise<Object>}
 */
export async function updateOrganizerAction(actionId, payload) {
  try {
    const { data } = await httpClient.patch(`/organizer/actions/${actionId}`, toApiActionRequest(payload))
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Moves an action to a new lifecycle status — the allowed-transition graph and the
 * past-date republish guard are both enforced server-side now
 * (`organizerActionStatus.js`'s copy is used only to decide which transitions to
 * *offer* in the UI, never as the source of truth).
 *
 * @param {string} actionId
 * @param {string} status
 * @returns {Promise<Object>}
 */
export async function changeOrganizerActionStatus(actionId, status) {
  try {
    const { data } = await httpClient.post(`/organizer/actions/${actionId}/status`, {
      status: organizerStatusToApiLifecycle(status)
    })
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Read-only real participant list for an organizer-owned action
 * (`GET /organizer/actions/{id}/participants`) — ownership is enforced
 * server-side (a foreign-owned/unknown action id 404s the same way every other
 * organizer endpoint does).
 *
 * @param {string} actionId
 * @returns {Promise<Array<Object>>}
 */
export async function getOrganizerActionParticipants(actionId) {
  try {
    const { data } = await httpClient.get(`/organizer/actions/${actionId}/participants?size=200`)
    return data.content.map(normalizeApiOrganizerParticipant)
  } catch (err) {
    throw toDomainError(err)
  }
}
