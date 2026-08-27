package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Covers signature failure, malformed token, a {@code jti} that no longer matches
 * the action's current token (superseded by a regenerate), AND an {@code
 * organizerId} claim mismatch — all collapse to this one code (ADR-6) so a forged or
 * stale token is never distinguishable from a merely-invalid one. */
public class AttendanceInvalidTokenException extends DomainException {
    public AttendanceInvalidTokenException() {
        super("attendance.invalidToken", HttpStatus.UNAUTHORIZED, "This QR code is not valid.");
    }
}
