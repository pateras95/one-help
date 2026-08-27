package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceParticipationNotFoundException extends DomainException {
    public AttendanceParticipationNotFoundException() {
        super("attendance.participationNotFound", HttpStatus.NOT_FOUND, "No participation was found.");
    }
}
