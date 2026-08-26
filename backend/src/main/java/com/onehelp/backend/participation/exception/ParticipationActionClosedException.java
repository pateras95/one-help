package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code participation.actionClosed}, 409 (error-contract.md § Participation,
 * ADR-10) — covers a past-{@code startAt} action and a {@code CLOSED}/{@code
 * CANCELLED} lifecycle status alike: the action is (or was) publicly visible, but is
 * no longer accepting new joins.
 */
public class ParticipationActionClosedException extends DomainException {
    public ParticipationActionClosedException() {
        super("participation.actionClosed", HttpStatus.CONFLICT, "This action is no longer accepting participants.");
    }
}
