package com.onehelp.backend.participation.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code participation.organizationNotApproved}, 403 (error-contract.md §
 * Participation, ADR-10) — the action's owning organization is not (or no longer)
 * {@code APPROVED}, distinct from {@link ParticipationActionNotModeratedException}.
 */
public class ParticipationOrganizationNotApprovedException extends DomainException {
    public ParticipationOrganizationNotApprovedException() {
        super(
                "participation.organizationNotApproved",
                HttpStatus.FORBIDDEN,
                "This action's organization is not currently approved.");
    }
}
