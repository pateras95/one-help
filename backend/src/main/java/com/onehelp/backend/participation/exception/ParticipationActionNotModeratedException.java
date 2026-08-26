package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code participation.actionNotModerated}, 403 (error-contract.md § Participation,
 * ADR-10) — the action's moderation review is not (or no longer) {@code APPROVED}
 * (still {@code PENDING_REVIEW}, or {@code REJECTED}/{@code HIDDEN}).
 */
public class ParticipationActionNotModeratedException extends DomainException {
    public ParticipationActionNotModeratedException() {
        super(
                "participation.actionNotModerated",
                HttpStatus.FORBIDDEN,
                "This action has not been approved for public participation yet.");
    }
}
