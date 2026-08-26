package com.onehelp.backend.participation.dto;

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
 */
public record OrganizerParticipantResponse(
        UUID participationId,
        ParticipationStatus status,
        Instant joinedAt,
        Instant cancelledAt,
        UserSummaryResponse volunteer) {}
