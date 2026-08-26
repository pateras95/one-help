package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.organizations.dto.LocalizedText;
import com.onehelp.backend.users.dto.UserSummaryResponse;
import java.time.Instant;
import java.util.UUID;

/**
 * Sensitivity: owner (the owning organizer) or admin. Same fields as
 * {@link ActionDetailsResponse} but from the owner's perspective — full
 * {@code moderationStatus}/{@code moderationReason}/{@code moderationReviewedAt}
 * always included (no gating, since the caller already is the owner or an admin),
 * plus the real {@code lifecycleStatus} (not the computed public {@code status}) and
 * optimistic-lock metadata. {@code organizationSummary}/{@code organizer} are
 * redundant for the organizer's own view (they already know their own organization)
 * but required for {@code GET /admin/actions}, which reuses this same response shape
 * across every organization's actions — without them the admin has no way to tell
 * whose action they are looking at.
 */
public record OrganizerActionResponse(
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
        ActionLifecycleStatus lifecycleStatus,
        ActionModerationStatus moderationStatus,
        String moderationReason,
        Instant moderationReviewedAt,
        Instant createdAt,
        Instant updatedAt,
        Long version,
        OrganizationSummaryRef organizationSummary,
        UserSummaryResponse organizer) {}
