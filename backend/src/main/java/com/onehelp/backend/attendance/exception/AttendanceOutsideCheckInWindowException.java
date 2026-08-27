package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** New (ADR-11) — QR self-check-in only. The check-in window opens 30 minutes before
 * an action's {@code startAt} and closes 180 minutes after it; a scan outside that
 * window is rejected. Never enforced for organizer manual check-in (organizer
 * discretion — the whole reason manual check-in exists is to cover exactly the cases
 * this hard gate would otherwise block). */
public class AttendanceOutsideCheckInWindowException extends DomainException {
    public AttendanceOutsideCheckInWindowException() {
        super("attendance.outsideCheckInWindow", HttpStatus.CONFLICT, "Check-in is not open for this action right now.");
    }
}
