package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code action.notFound}, 404 — covers both "does not exist" and "exists but is not
 * publicly visible / not owned by this caller" (ADR-13's 404-vs-403 policy, and the
 * same consolidation already applied to organizations: {@code action.notOwner} from
 * the original mock vocabulary is intentionally folded into this single code, never
 * disclosing which case applies).
 */
public class ActionNotFoundException extends DomainException {
    public ActionNotFoundException() {
        super("action.notFound", HttpStatus.NOT_FOUND, "No action was found.");
    }
}
