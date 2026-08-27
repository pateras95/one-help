package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** New — not enumerated in error-contract.md's original attendance table (written
 * before this phase resolved the exact shape of {@code GET
 * /organizer/actions/{id}/qr-token}). Returned when no active (unexpired) QR session
 * exists for the action yet — a normal, expected state on first load, not a real
 * error; the frontend treats this 404 the same way {@code
 * participation.participationNotFound} is already treated elsewhere (resolve to
 * {@code null}, not a surfaced error). */
public class AttendanceQrSessionNotFoundException extends DomainException {
    public AttendanceQrSessionNotFoundException() {
        super("attendance.qrSessionNotFound", HttpStatus.NOT_FOUND, "No active check-in code exists for this action.");
    }
}
