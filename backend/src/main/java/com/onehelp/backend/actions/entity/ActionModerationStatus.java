package com.onehelp.backend.actions.entity;

/**
 * Admin-managed moderation state — distinct from {@link ActionLifecycleStatus}
 * (organizer-managed). Drives public visibility jointly with the lifecycle status and
 * the owning organization's own status (ADR-13).
 *
 * <p>Valid transitions: {@code PENDING_REVIEW -> APPROVED},
 * {@code PENDING_REVIEW -> REJECTED} (reason required), {@code APPROVED -> HIDDEN},
 * {@code HIDDEN -> APPROVED}. {@code REJECTED} is terminal;
 * {@code PENDING_REVIEW -> HIDDEN} and {@code HIDDEN -> REJECTED}/{@code
 * PENDING_REVIEW} are all invalid.
 */
public enum ActionModerationStatus {
    PENDING_REVIEW,
    APPROVED,
    REJECTED,
    HIDDEN
}
