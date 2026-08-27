package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceNotConfirmedException extends DomainException {
    public AttendanceNotConfirmedException() {
        super("attendance.notConfirmed", HttpStatus.CONFLICT, "There is no confirmed participation for this action.");
    }
}
