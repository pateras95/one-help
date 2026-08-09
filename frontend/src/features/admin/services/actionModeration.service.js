import { httpClient, extractApiError } from '@/services/http'
import {
  normalizeApiOrganizerAction,
  toApiActionRequest,
  organizerStatusToApiLifecycle,
  moderationIdToApi
} from '@/services/normalizeApiAction'
import { ADMIN_ERROR } from '../utils/adminErrors'
import { ACTION_MODERATION_STATUS } from '../utils/actionModerationStatus'

/**
 * Real backend calls (`GET/PATCH /api/v1/admin/actions`, `.../moderation`,
 * `.../status` — docs/backend-discovery/api-actions.md). Unlike the mock this
 * replaces, none of these take an `adminUserId` parameter — the backend always
 * derives the acting administrator from the bearer token.
 *
 * Admin activity-log entries are no longer written here — that backend domain is
 * explicitly out of scope this phase, matching the precedent already set when
 * `admin/services/organizations.service.js` moved off its own mock.
 */

const CODE_MAP = {
  'action.notFound': ADMIN_ERROR.NOT_FOUND,
  'action.invalidTransition': ADMIN_ERROR.INVALID_TRANSITION,
  'action.moderationNotPending': ADMIN_ERROR.INVALID_TRANSITION,
  'action.rejectionReasonRequired': ADMIN_ERROR.REASON_REQUIRED,
  'action.capacityBelowConfirmed': ADMIN_ERROR.CAPACITY_BELOW_CONFIRMED,
  'action.actionDateInPast': ADMIN_ERROR.INVALID_TRANSITION,
  'validation.failed': ADMIN_ERROR.INVALID_REQUEST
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
 * All actions across every organization, decorated with moderation + organization
 * info — the admin actions-moderation list.
 *
 * @returns {Promise<Array<Object>>}
 */
export async function getModeratedActions() {
  try {
    const { data } = await httpClient.get('/admin/actions?size=100')
    const decorated = data.content.map(normalizeApiOrganizerAction)
    decorated.sort((a, b) => new Date(`${b.date}T${b.startTime}`) - new Date(`${a.date}T${a.startTime}`))
    return decorated
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * @param {string} actionId
 * @returns {Promise<Object|null>}
 */
export async function getModeratedActionById(actionId) {
  try {
    const { data } = await httpClient.get(`/admin/actions/${actionId}`)
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    const apiError = extractApiError(err)
    if (apiError.code === 'action.notFound') return null
    throw toDomainError(err)
  }
}

async function moderate(actionId, status, reason = null) {
  try {
    const { data } = await httpClient.post(`/admin/actions/${actionId}/moderation`, {
      status: moderationIdToApi(status),
      reason
    })
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/** @param {string} actionId @returns {Promise<Object>} */
export async function approveAction(actionId) {
  return moderate(actionId, ACTION_MODERATION_STATUS.APPROVED)
}

/** @param {string} actionId @param {string} reason @returns {Promise<Object>} */
export async function rejectAction(actionId, reason) {
  return moderate(actionId, ACTION_MODERATION_STATUS.REJECTED, reason)
}

/** @param {string} actionId @returns {Promise<Object>} */
export async function hideAction(actionId) {
  return moderate(actionId, ACTION_MODERATION_STATUS.HIDDEN)
}

/** Restores a hidden action back to `approved`. @param {string} actionId @returns {Promise<Object>} */
export async function restoreAction(actionId) {
  return moderate(actionId, ACTION_MODERATION_STATUS.APPROVED)
}

/**
 * Edits an action's own content fields from the admin side — the backend applies the
 * exact same field validation the organizer's own edit form goes through
 * (`ActionUpdateRequest`), so an admin edit can never produce a record the
 * organizer-facing form would itself reject. Moderation status and lifecycle status
 * are both untouched here — see `approveAction`/`rejectAction`/`hideAction`/
 * `restoreAction` and `changeActionLifecycleStatus`.
 *
 * @param {string} actionId
 * @param {Object} payload - Same shape as the organizer's own edit form.
 * @returns {Promise<Object>}
 */
export async function updateActionDetails(actionId, payload) {
  try {
    const { data } = await httpClient.patch(`/admin/actions/${actionId}`, toApiActionRequest(payload))
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}

/**
 * Moves an action's lifecycle status (draft/published/closed/cancelled) from the
 * admin side — the allowed-transition graph, the organization gate, and the
 * closed→published past-date guard are all enforced server-side by the exact same
 * shared implementation the organizer's own transition endpoint uses
 * (`OrganizerActionServiceImpl.applyLifecycleTransition`), so there is only one place
 * those rules live.
 *
 * @param {string} actionId
 * @param {string} status
 * @returns {Promise<Object>}
 */
export async function changeActionLifecycleStatus(actionId, status) {
  try {
    const { data } = await httpClient.post(`/admin/actions/${actionId}/status`, {
      status: organizerStatusToApiLifecycle(status)
    })
    return normalizeApiOrganizerAction(data)
  } catch (err) {
    throw toDomainError(err)
  }
}
