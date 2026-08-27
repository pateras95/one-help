package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceActionNotJoinableException extends DomainException {
    public AttendanceActionNotJoinableException() {
        super("attendance.actionNotJoinable", HttpStatus.CONFLICT, "This action no longer accepts check-ins.");
    }
}
