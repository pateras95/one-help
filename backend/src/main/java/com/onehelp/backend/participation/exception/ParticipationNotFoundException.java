package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code participation.participationNotFound}, 404 (error-contract.md §
 * Participation) — no currently-confirmed participation exists to cancel, or none of
 * any status exists for {@code GET /actions/{id}/participation}.
 */
public class ParticipationNotFoundException extends DomainException {
    public ParticipationNotFoundException() {
        super("participation.participationNotFound", HttpStatus.NOT_FOUND, "No participation was found.");
    }
}
