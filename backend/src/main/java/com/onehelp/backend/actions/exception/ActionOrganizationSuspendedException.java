package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.organizationSuspended}, 403 — a suspended organization cannot
 * create, edit, or change the status of any action (the organization gate, applied
 * to every mutation, matching the mock's {@code checkOrganizationGate} exactly). */
public class ActionOrganizationSuspendedException extends DomainException {
    public ActionOrganizationSuspendedException() {
        super(
                "action.organizationSuspended",
                HttpStatus.FORBIDDEN,
                "Your organization is currently suspended and cannot manage actions.");
    }
}
