package com.onehelp.backend.attendance.dto;

import com.onehelp.backend.attendance.entity.AttendanceStatus;
import com.onehelp.backend.attendance.entity.CheckInMethod;
import java.time.Instant;
import java.util.UUID;

/**
 * Sensitivity: self (the checked-in volunteer's own view), owner (the owning
 * organizer), or admin. {@code recordedByOrganizerId} is populated only for the
 * owner/admin view — never on the volunteer's own ({@link
 * com.onehelp.backend.attendance.mapper.AttendanceMapper} nulls it out for the self
 * view), the same context-dependent-field-population technique already used by
 * {@code UserSummaryResponse}.
 */
public record AttendanceResponse(
        UUID id,
        UUID participationId,
        UUID actionId,
        UUID userId,
        AttendanceStatus status,
        Instant checkedInAt,
        Instant checkedOutAt,
        CheckInMethod checkInMethod,
        UUID recordedByOrganizerId) {}
