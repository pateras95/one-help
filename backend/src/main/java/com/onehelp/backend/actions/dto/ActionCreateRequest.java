package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionUrgency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/**
 * {@code POST /organizer/actions}. {@code lifecycleStatus} is accepted only here
 * (create) — must be {@code DRAFT} or {@code PUBLISHED}; absent/rejected on
 * {@link ActionUpdateRequest} (status changes go through the dedicated transition
 * endpoint only, matching the mock's own separation of "edit" vs. "change status").
 * {@code organizationId}/{@code organizerId} are deliberately never fields here — the
 * caller's own organization is always resolved from the authenticated principal.
 */
public record ActionCreateRequest(
        @NotNull ActionCategory category,
        @Valid @NotNull LocalizedTitleRequest title,
        @Valid @NotNull LocalizedActionDescriptionRequest description,
        @Valid @NotNull LocalizedLocationNameRequest locationName,
        @Valid @NotNull LocalizedMunicipalityRequest municipality,
        Double latitude,
        Double longitude,
        @NotNull @Future Instant startAt,
        Instant endAt,
        String timezone,
        @NotNull @Min(1) Integer capacity,
        @NotNull ActionUrgency urgency,
        RequiredEquipment requiredEquipment,
        @NotNull ActionLifecycleStatus lifecycleStatus) {}
