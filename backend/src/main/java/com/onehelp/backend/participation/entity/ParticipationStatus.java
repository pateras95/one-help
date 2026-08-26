package com.onehelp.backend.participation.entity;

/**
 * Only two statuses exist (domain-model-and-state-machines.md § ParticipationStatus).
 * Rejoining after a cancellation always inserts a brand-new {@link Participation} row
 * rather than reviving the cancelled one — {@code CANCELLED -> CONFIRMED} is not a
 * valid transition, so history is preserved.
 */
public enum ParticipationStatus {
    CONFIRMED,
    CANCELLED
}
