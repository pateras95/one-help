package com.onehelp.backend.participation.dto;

import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.attendance.dto.AttendanceResponse;

/**
 * Composed for the "My Actions" screen (dto-catalogue.md § MyActionResponse) — wraps
 * a {@link ParticipationResponse} with the real {@link ActionSummaryResponse} for that
 * action so the frontend never needs a second, per-row Action-detail call.
 * {@code action} is {@code null} only if the action can no longer be resolved (never
 * expected in practice: {@code participations.action_id} is {@code ON DELETE CASCADE},
 * so a participation cannot outlive its action) — the frontend classifies this as an
 * "unknown" bucket rather than silently defaulting to "upcoming".
 *
 * <p>{@code attendance} is {@code null} whenever no check-in has happened yet for
 * this participation — batch-fetched by the service (never a per-row query, PART 9's
 * "no N+1 attendance calls" requirement) and always the volunteer's own view (its
 * {@code recordedByOrganizerId} is never populated here).
 */
public record MyActionResponse(
        ParticipationResponse participation, ActionSummaryResponse action, AttendanceResponse attendance) {}
