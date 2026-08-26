package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.rejectionReasonRequired}, 422. */
public class ActionRejectionReasonRequiredException extends DomainException {
    public ActionRejectionReasonRequiredException() {
        super("action.rejectionReasonRequired", HttpStatus.UNPROCESSABLE_ENTITY, "A rejection reason is required.");
    }
}
