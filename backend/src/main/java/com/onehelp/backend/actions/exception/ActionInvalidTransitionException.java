package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.invalidTransition}, 400 — an illegal lifecycle or moderation
 * transition (domain-model-and-state-machines.md's transition tables). */
public class ActionInvalidTransitionException extends DomainException {
    public ActionInvalidTransitionException() {
        super("action.invalidTransition", HttpStatus.BAD_REQUEST, "This status change is not allowed.");
    }
}
