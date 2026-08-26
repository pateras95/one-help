package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.organizationNotApproved}, 403 — publishing (not drafting) requires
 * the organization to be {@code APPROVED}. Structurally, an {@code ORGANIZER}'s
 * organization is always {@code APPROVED} or {@code SUSPENDED} (never
 * {@code PENDING}/{@code REJECTED} — ADR-4/ADR-8's coupling), so this is defensive,
 * matching the mock's own gate exactly. */
public class ActionOrganizationNotApprovedException extends DomainException {
    public ActionOrganizationNotApprovedException() {
        super(
                "action.organizationNotApproved",
                HttpStatus.FORBIDDEN,
                "Your organization must be approved before publishing actions.");
    }
}
