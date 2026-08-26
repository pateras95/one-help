package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code participation.actionNotFound}, 404 — a distinct code from the Actions
 * domain's own {@code action.notFound}, per error-contract.md § Participation. Covers
 * both a genuinely unknown action id and a {@code DRAFT} action a volunteer should
 * never be able to discover exists (same non-disclosure policy ADR-13 already applies
 * to public discovery).
 */
public class ParticipationActionNotFoundException extends DomainException {
    public ParticipationActionNotFoundException() {
        super("participation.actionNotFound", HttpStatus.NOT_FOUND, "No action was found.");
    }
}
