package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code participation.actionFull}, 409 (error-contract.md § Participation). */
public class ParticipationActionFullException extends DomainException {
    public ParticipationActionFullException() {
        super("participation.actionFull", HttpStatus.CONFLICT, "This action has reached its capacity.");
    }
}
