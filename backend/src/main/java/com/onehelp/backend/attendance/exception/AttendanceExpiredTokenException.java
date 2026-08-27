package com.onehelp.backend.attendance.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

public class AttendanceExpiredTokenException extends DomainException {
    public AttendanceExpiredTokenException() {
        super("attendance.expiredToken", HttpStatus.UNAUTHORIZED, "This QR code has expired.");
    }
}
