package com.onehelp.backend.auth.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * {@code auth.invalidCredentials}, 401 — one deliberately identical error for an
 * unknown email and a wrong password, so the login endpoint cannot be used to find
 * out which email addresses have an account.
 */
public class InvalidCredentialsException extends DomainException {
    public InvalidCredentialsException() {
        super("auth.invalidCredentials", HttpStatus.UNAUTHORIZED, "Incorrect email or password.");
    }
}
