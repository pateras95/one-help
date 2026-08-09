import { ORGANIZER_ACTION_STATUS } from './organizerActionStatus'
import { ACTION_MODERATION_STATUS } from '@/features/admin/utils/actionModerationStatus'

/**
 * The combined state an Organizer needs to understand their Action's real public
 * standing. `organizerStatus` (lifecycle) alone is not enough — an Action only
 * becomes publicly visible once its moderation review is also `APPROVED`
 * (`v_public_actions`, ADR-13). Published/closed but not-yet-approved must never be
 * shown as "publicly visible".
 */
export const ORGANIZER_VISIBILITY_STATE = {
  DRAFT: 'draft',
  PENDING_REVIEW: 'pendingReview',
  VISIBLE: 'visible',
  REJECTED: 'rejected',
  HIDDEN: 'hidden',
  CLOSED: 'closed',
  CANCELLED: 'cancelled'
}

/**
 * @param {{organizerStatus: string, moderationStatus: string}} action
 * @returns {string} one of `ORGANIZER_VISIBILITY_STATE`
 */
export function computeOrganizerVisibilityState({ organizerStatus, moderationStatus }) {
  if (organizerStatus === ORGANIZER_ACTION_STATUS.DRAFT) return ORGANIZER_VISIBILITY_STATE.DRAFT
  if (organizerStatus === ORGANIZER_ACTION_STATUS.CANCELLED) return ORGANIZER_VISIBILITY_STATE.CANCELLED

  // organizerStatus is now published or closed — moderation decides whether the
  // Action is actually public, regardless of lifecycle status.
  if (moderationStatus === ACTION_MODERATION_STATUS.PENDING_REVIEW) return ORGANIZER_VISIBILITY_STATE.PENDING_REVIEW
  if (moderationStatus === ACTION_MODERATION_STATUS.REJECTED) return ORGANIZER_VISIBILITY_STATE.REJECTED
  if (moderationStatus === ACTION_MODERATION_STATUS.HIDDEN) return ORGANIZER_VISIBILITY_STATE.HIDDEN

  // moderationStatus === approved
  return organizerStatus === ORGANIZER_ACTION_STATUS.CLOSED
    ? ORGANIZER_VISIBILITY_STATE.CLOSED
    : ORGANIZER_VISIBILITY_STATE.VISIBLE
}

/** Whether this state means volunteers can currently see the Action in `/actions`. */
export function isOrganizerVisibilityStatePublic(state) {
  return state === ORGANIZER_VISIBILITY_STATE.VISIBLE || state === ORGANIZER_VISIBILITY_STATE.CLOSED
}

const CHIP_COLOR = {
  [ORGANIZER_VISIBILITY_STATE.DRAFT]: 'textSecondary',
  [ORGANIZER_VISIBILITY_STATE.PENDING_REVIEW]: 'warning',
  [ORGANIZER_VISIBILITY_STATE.VISIBLE]: 'success',
  [ORGANIZER_VISIBILITY_STATE.REJECTED]: 'error',
  [ORGANIZER_VISIBILITY_STATE.HIDDEN]: 'error',
  [ORGANIZER_VISIBILITY_STATE.CLOSED]: 'success',
  [ORGANIZER_VISIBILITY_STATE.CANCELLED]: 'error'
}

/** @param {string} state */
export function organizerVisibilityStateColor(state) {
  return CHIP_COLOR[state] ?? 'textSecondary'
}
