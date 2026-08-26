package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code participation.alreadyJoined}, 409 (error-contract.md § Participation). */
public class ParticipationAlreadyJoinedException extends DomainException {
    public ParticipationAlreadyJoinedException() {
        super("participation.alreadyJoined", HttpStatus.CONFLICT, "You have already joined this action.");
    }
}
