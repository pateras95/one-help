package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionUrgency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Same fields as {@link ActionCreateRequest} minus {@code lifecycleStatus} — status
 * changes only ever happen through {@code POST /organizer/actions/{id}/status}. */
public record ActionUpdateRequest(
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
        RequiredEquipment requiredEquipment) {}
