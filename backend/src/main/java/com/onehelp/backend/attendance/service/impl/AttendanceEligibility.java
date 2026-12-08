package com.onehelp.backend.attendance.service.impl;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.attendance.exception.AttendanceActionNotJoinableException;
import com.onehelp.backend.attendance.exception.AttendanceOutsideCheckInWindowException;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import java.time.Instant;

/**
 * The single shared check-in eligibility rule (PART 8/17/21 — never varied between
 * QR generation, organizer scan, and manual check-in). Two independent gates:
 *
 * <p><b>Action state gate</b> ({@link #requireCheckInEligible}) — applies to every
 * check-in method alike. The approved state-machine table (domain-model-and-state-
 * machines.md § Attendance) requires the action to be "published & visible," which
 * reads as the same visibility-level policy {@code v_public_actions} already applies
 * (lifecycle {@code PUBLISHED} or {@code CLOSED}, moderation {@code APPROVED},
 * organization {@code APPROVED}) — deliberately BROADER than join-eligibility (which
 * excludes {@code CLOSED}), not narrower: a volunteer who joined while {@code
 * PUBLISHED} must still be able to check in after the organizer moves the action to
 * {@code CLOSED}. This resolves an ambiguity the source architecture docs left open
 * (see the phase report's Remaining TODO / boundary notes) using the narrowest
 * reading consistently supported by the docs' own wording, not a guess.
 *
 * <p><b>Check-in window gate</b> ({@link #requireWithinCheckInWindow}) — QR
 * self-check-in only (ADR-11); never called for manual check-in, which is
 * organizer-discretion by design. {@code start_at} is already an absolute UTC {@link
 * Instant} in the database/entity, so the window is plain instant arithmetic — no
 * timezone conversion is needed here (the action's {@code timezone} column only
 * matters for display elsewhere).
 */
final class AttendanceEligibility {

    static final int OPENS_MINUTES_BEFORE_START = 30;
    static final int CLOSES_MINUTES_AFTER_START = 180;
    static final int CLOSES_MINUTES_AFTER_END = 60;

    private AttendanceEligibility() {}

    static void requireCheckInEligible(Action action, ActionModeration moderation, Organization organization) {
        if (action.getLifecycleStatus() == ActionLifecycleStatus.DRAFT
                || action.getLifecycleStatus() == ActionLifecycleStatus.CANCELLED) {
            throw new AttendanceActionNotJoinableException();
        }
        if (moderation.getStatus() != ActionModerationStatus.APPROVED) {
            throw new AttendanceActionNotJoinableException();
        }
        if (organization.getStatus() != OrganizationStatus.APPROVED) {
            throw new AttendanceActionNotJoinableException();
        }
    }

    static void requireWithinCheckInWindow(Action action, Instant now) {
        Instant opensAt = action.getStartAt().minusSeconds(OPENS_MINUTES_BEFORE_START * 60L);
        // With an explicit end time the window closes CLOSES_MINUTES_AFTER_END after it;
        // otherwise it falls back to a fixed span after the start.
        Instant closesAt = action.getEndAt() != null
                ? action.getEndAt().plusSeconds(CLOSES_MINUTES_AFTER_END * 60L)
                : action.getStartAt().plusSeconds(CLOSES_MINUTES_AFTER_START * 60L);
        if (now.isBefore(opensAt) || now.isAfter(closesAt)) {
            throw new AttendanceOutsideCheckInWindowException();
        }
    }
}
