package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.organizations.dto.LocalizedText;
import java.time.Instant;
import java.util.UUID;

/**
 * Sensitivity: public, with two fields gated to the owning organizer or an admin.
 * {@code GET /actions/{id}}. Extends {@link ActionSummaryResponse}'s fields with
 * {@code description}/{@code requiredEquipment}/coordinates/full
 * {@code organizationDetails}; {@code moderationStatus}/{@code moderationReason} are
 * only populated when the caller is the owning organizer or an administrator (never
 * to an anonymous or unrelated caller).
 */
public record ActionDetailsResponse(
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
        RequiredEquipment requiredEquipment,
        ActionDisplayStatus status,
        OrganizationPublicSummary organizationDetails,
        ActionModerationStatus moderationStatus,
        String moderationReason) {}
