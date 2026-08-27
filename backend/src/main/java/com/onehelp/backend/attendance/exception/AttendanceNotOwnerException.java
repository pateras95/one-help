package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** 404, not 403 — direct ids never establish ownership, and a non-owner must never
 * learn a resource exists at all (security-and-authentication.md's non-disclosure
 * policy). */
public class AttendanceNotOwnerException extends DomainException {
    public AttendanceNotOwnerException() {
        super("attendance.notOwner", HttpStatus.NOT_FOUND, "You do not have access to this action.");
    }
}
