package com.onehelp.backend.actions.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** {@code action.invalidCoordinates}, 422 — latitude/longitude must be both present
 * or both absent (a location pin is optional, but partial coordinates are not
 * meaningful). Individual range checks (-90..90 / -180..180) are DB {@code CHECK}
 * constraints; this specific both-or-neither rule is cross-field, checked
 * service-side. */
public class ActionInvalidCoordinatesException extends DomainException {
    public ActionInvalidCoordinatesException() {
        super(
                "action.invalidCoordinates",
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Latitude and longitude must both be set, or both left empty.");
    }
}
