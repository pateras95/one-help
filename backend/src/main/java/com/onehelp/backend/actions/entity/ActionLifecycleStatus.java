package com.onehelp.backend.actions.entity;

/**
 * An action's organizer-managed lifecycle — distinct from {@link ActionModerationStatus}
 * (admin-managed). See
 * docs/backend-architecture/domain-model-and-state-machines.md § ActionLifecycleStatus
 * for the full transition table.
 *
 * <p>Valid transitions: {@code DRAFT -> PUBLISHED}, {@code DRAFT -> CANCELLED},
 * {@code PUBLISHED -> CLOSED}, {@code PUBLISHED -> CANCELLED},
 * {@code CLOSED -> PUBLISHED} (only while {@code startAt} is still in the future).
 * {@code CANCELLED} is terminal; {@code DRAFT -> CLOSED} and {@code CLOSED ->
 * CANCELLED} are both invalid.
 */
public enum ActionLifecycleStatus {
    DRAFT,
    PUBLISHED,
    CLOSED,
    CANCELLED
}
