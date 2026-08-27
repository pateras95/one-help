package com.onehelp.backend.participation.dto;

import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.users.dto.UserSummaryResponse;
import java.time.Instant;
import java.util.UUID;

/**
 * Sensitivity: owner (the owning organizer) or admin. Reuses the existing
 * {@link UserSummaryResponse} projection (never the {@code User} entity itself) —
 * it already includes {@code email}, which an organizer needs to contact a confirmed
 * volunteer (dto-catalogue.md § UserSummaryResponse). No password data, refresh
 * tokens, or unrelated profile fields are ever exposed.
 *
 * <p>{@code attendance} is {@code null} until this participant checks in —
 * batch-fetched by the service (never a per-row query, PART 9's "no N+1 attendance
 * calls" requirement) and always the owning organizer's view (its {@code
 * recordedByOrganizerId} is populated).
 */
public record OrganizerParticipantResponse(
        UUID participationId,
        ParticipationStatus status,
        Instant joinedAt,
        Instant cancelledAt,
        UserSummaryResponse volunteer,
        AttendanceResponse attendance) {}
