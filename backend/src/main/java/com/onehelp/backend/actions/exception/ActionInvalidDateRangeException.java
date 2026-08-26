package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.invalidDateRange}, 422 — {@code endAt}, when present, must be after
 * {@code startAt}. A cross-field rule, checked service-side (bean validation on a
 * single nullable field can't express "after another field"). */
public class ActionInvalidDateRangeException extends DomainException {
    public ActionInvalidDateRangeException() {
        super("action.invalidDateRange", HttpStatus.UNPROCESSABLE_ENTITY, "The end time must be after the start time.");
    }
}
