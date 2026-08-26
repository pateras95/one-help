package com.onehelp.backend.actions.dto;

/**
 * Computed-only display status (never persisted) — derived from
 * {@code lifecycleStatus} + {@code startAt} + capacity vs. {@code registeredCount},
 * matching the mock's own {@code computeStatus} exactly:
 * {@code CLOSED} lifecycle → {@code CLOSED}; else {@code startAt} in the past →
 * {@code COMPLETED}; else at/over capacity → {@code FULL}; else {@code OPEN}.
 *
 * <p>{@code FULL} cannot actually trigger until the Participation phase exists —
 * {@code registeredCount} is always {@code 0} this phase (see
 * docs/backend-discovery/api-actions.md § Capacity).
 */
public enum ActionDisplayStatus {
    OPEN,
    FULL,
    CLOSED,
    COMPLETED
}
