package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceInvalidRequestException extends DomainException {
    public AttendanceInvalidRequestException() {
        super("attendance.invalidRequest", HttpStatus.UNPROCESSABLE_ENTITY, "This request could not be processed.");
    }
}
