package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceAlreadyCheckedInException extends DomainException {
    public AttendanceAlreadyCheckedInException() {
        super("attendance.alreadyCheckedIn", HttpStatus.CONFLICT, "This participant has already checked in.");
    }
}
