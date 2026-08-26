package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.moderationNotPending}, 400 — approve/reject are only valid from
 * {@code PENDING_REVIEW}. */
public class ActionModerationNotPendingException extends DomainException {
    public ActionModerationNotPendingException() {
        super(
                "action.moderationNotPending",
                HttpStatus.BAD_REQUEST,
                "This action is not currently pending moderation review.");
    }
}
