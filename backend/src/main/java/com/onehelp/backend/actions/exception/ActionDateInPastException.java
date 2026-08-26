package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.actionDateInPast}, 400 — republishing a {@code CLOSED} action
 * (`CLOSED -> PUBLISHED`) is only allowed while {@code startAt} is still in the
 * future. */
public class ActionDateInPastException extends DomainException {
    public ActionDateInPastException() {
        super("action.actionDateInPast", HttpStatus.BAD_REQUEST, "This action's start time has already passed.");
    }
}
