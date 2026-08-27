package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Covers both "no attendance record exists" and "the record is already checked
 * out" — a check-out target must be a currently {@code CHECKED_IN} row. */
public class AttendanceNotCheckedInException extends DomainException {
    public AttendanceNotCheckedInException() {
        super("attendance.notCheckedIn", HttpStatus.CONFLICT, "There is no active check-in to check out from.");
    }
}
