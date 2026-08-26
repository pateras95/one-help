package com.onehelp.backend.actions.entity;

/**
 * An action's focus area. Descriptive attribute, no transitions. This is the
 * canonical definition of this vocabulary — {@code organizations.categories} (an
 * organization's self-declared focus areas) reuses these exact values rather than
 * duplicating them, per domain-model-and-state-machines.md's documented intent
 * ("reused identically as the allowed values for organizations.categories").
 */
public enum ActionCategory {
    EMERGENCY,
    HEALTH,
    ENVIRONMENT,
    SOCIAL,
    ANIMALS
}
