package com.onehelp.backend.attendance.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** {@code organizerId} is deliberately not a field — always the authenticated
 * principal. This is the real, ownership-scoped replacement for the frontend's former
 * {@code getParticipationById} stub: the service resolves {@code participationId} via
 * {@code ParticipationRepository.findById}, then re-derives ownership from the
 * authenticated organizer rather than trusting anything about the id itself. */
public record ManualCheckInRequest(@NotNull UUID participationId) {}
