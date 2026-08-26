package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import java.util.Map;
import java.util.Set;

/**
 * The one authoritative lifecycle transition table (domain-model-and-state-
 * machines.md § ActionLifecycleStatus), shared by both the organizer- and
 * admin-initiated status-change paths — never duplicated.
 */
final class ActionLifecycleTransitions {

    private static final Map<ActionLifecycleStatus, Set<ActionLifecycleStatus>> ALLOWED = Map.of(
            ActionLifecycleStatus.DRAFT, Set.of(ActionLifecycleStatus.PUBLISHED, ActionLifecycleStatus.CANCELLED),
            ActionLifecycleStatus.PUBLISHED, Set.of(ActionLifecycleStatus.CLOSED, ActionLifecycleStatus.CANCELLED),
            ActionLifecycleStatus.CLOSED, Set.of(ActionLifecycleStatus.PUBLISHED),
            ActionLifecycleStatus.CANCELLED, Set.of());

    private ActionLifecycleTransitions() {}

    static boolean isAllowed(ActionLifecycleStatus from, ActionLifecycleStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }
}
