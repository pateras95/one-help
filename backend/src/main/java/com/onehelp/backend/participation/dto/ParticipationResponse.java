package com.onehelp.backend.participation.dto;

import com.onehelp.backend.participation.entity.ParticipationStatus;
import java.time.Instant;
import java.util.UUID;

/** Sensitivity: self — a volunteer only ever sees their own participation. */
public record ParticipationResponse(
        UUID id, UUID actionId, ParticipationStatus status, Instant joinedAt, Instant cancelledAt) {}
