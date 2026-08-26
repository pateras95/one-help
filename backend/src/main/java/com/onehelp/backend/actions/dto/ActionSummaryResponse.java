package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.organizations.dto.LocalizedText;
import java.time.Instant;
import java.util.UUID;

/**
 * Sensitivity: public. One row of the public action list (`GET /actions`).
 * {@code registeredCount} is always {@code 0} this phase — no Participation backend
 * exists yet (see docs/backend-discovery/api-actions.md § Capacity); {@code status}
 * can therefore never actually resolve to {@code FULL} until that phase lands.
 * {@code latitude}/{@code longitude}/{@code description} are included here too (not
 * just on {@link ActionDetailsResponse}) so the public list/Map cards can render
 * without an extra per-action detail fetch — all three are already public on the
 * details response, so exposing them here is not a new disclosure.
 */
public record ActionSummaryResponse(
        UUID id,
        ActionCategory category,
        LocalizedText title,
        LocalizedText description,
        LocalizedText locationName,
        LocalizedText municipality,
        Double latitude,
        Double longitude,
        Instant startAt,
        Instant endAt,
        String timezone,
        Integer capacity,
        int registeredCount,
        ActionUrgency urgency,
        ActionDisplayStatus status,
        OrganizationSummaryRef organizationSummary) {}
