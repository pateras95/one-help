package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code action.capacityBelowConfirmed}, 409 — capacity may never be lowered below
 * the number of already-confirmed participants. The "confirmed count" is always
 * {@code 0} this phase (no Participation backend exists yet), so this check is
 * structurally unreachable in practice today — implemented now so the Participation
 * phase only needs to supply a real count, not add this rule from scratch (see
 * docs/backend-discovery/api-actions.md § Capacity).
 */
public class ActionCapacityBelowConfirmedException extends DomainException {
    public ActionCapacityBelowConfirmedException() {
        super(
                "action.capacityBelowConfirmed",
                HttpStatus.CONFLICT,
                "Capacity cannot be lower than the number of confirmed participants.");
    }
}
