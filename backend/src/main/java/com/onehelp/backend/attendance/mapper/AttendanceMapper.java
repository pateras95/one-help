package com.onehelp.backend.attendance.mapper;

import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.entity.Attendance;
import org.springframework.stereotype.Component;

/** Hand-written (trivial field copy plus one context-dependent field — not worth a
 * MapStruct interface). */
@Component
public class AttendanceMapper {

    /**
     * @param includeRecordedBy {@code true} for the owning organizer's or an admin's
     *     view; {@code false} for the checked-in volunteer's own view, which never
     *     sees who (if anyone) recorded a manual check-in on their behalf.
     */
    public AttendanceResponse toResponse(Attendance attendance, boolean includeRecordedBy) {
        return new AttendanceResponse(
                attendance.getId(),
                attendance.getParticipationId(),
                attendance.getActionId(),
                attendance.getUserId(),
                attendance.getStatus(),
                attendance.getCheckedInAt(),
                attendance.getCheckedOutAt(),
                attendance.getCheckInMethod(),
                includeRecordedBy ? attendance.getRecordedByOrganizerId() : null);
    }
}
