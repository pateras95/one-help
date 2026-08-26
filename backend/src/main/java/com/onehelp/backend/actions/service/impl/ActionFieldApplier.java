package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.LocalizedActionDescriptionRequest;
import com.onehelp.backend.actions.dto.LocalizedLocationNameRequest;
import com.onehelp.backend.actions.dto.LocalizedMunicipalityRequest;
import com.onehelp.backend.actions.dto.LocalizedTitleRequest;
import com.onehelp.backend.actions.dto.RequiredEquipment;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.actions.exception.ActionInvalidCoordinatesException;
import com.onehelp.backend.actions.exception.ActionInvalidDateRangeException;
import java.time.Instant;
import java.util.List;

/** Shared field-copy + cross-field validation for {@link ActionCreateRequest} and
 * {@link ActionUpdateRequest} — identical field sets (dto-catalogue.md), applied by
 * both create and update so the mapping/validation rule is never duplicated. */
final class ActionFieldApplier {

    private static final String DEFAULT_TIMEZONE = "Europe/Athens";

    private ActionFieldApplier() {}

    static void apply(Action action, ActionCreateRequest request) {
        apply(
                action,
                request.category(),
                request.title(),
                request.description(),
                request.locationName(),
                request.municipality(),
                request.latitude(),
                request.longitude(),
                request.startAt(),
                request.endAt(),
                request.timezone(),
                request.capacity(),
                request.urgency(),
                request.requiredEquipment());
    }

    static void apply(Action action, ActionUpdateRequest request) {
        apply(
                action,
                request.category(),
                request.title(),
                request.description(),
                request.locationName(),
                request.municipality(),
                request.latitude(),
                request.longitude(),
                request.startAt(),
                request.endAt(),
                request.timezone(),
                request.capacity(),
                request.urgency(),
                request.requiredEquipment());
    }

    private static void apply(
            Action action,
            ActionCategory category,
            LocalizedTitleRequest title,
            LocalizedActionDescriptionRequest description,
            LocalizedLocationNameRequest locationName,
            LocalizedMunicipalityRequest municipality,
            Double latitude,
            Double longitude,
            Instant startAt,
            Instant endAt,
            String timezone,
            Integer capacity,
            ActionUrgency urgency,
            RequiredEquipment requiredEquipment) {
        if ((latitude == null) != (longitude == null)) {
            throw new ActionInvalidCoordinatesException();
        }
        if (endAt != null && !endAt.isAfter(startAt)) {
            throw new ActionInvalidDateRangeException();
        }

        action.setCategory(category);
        action.setTitleEl(title.el().trim());
        action.setTitleEn(title.en().trim());
        action.setDescriptionEl(description.el().trim());
        action.setDescriptionEn(description.en().trim());
        action.setLocationNameEl(locationName.el().trim());
        action.setLocationNameEn(locationName.en().trim());
        action.setMunicipalityEl(municipality.el().trim());
        action.setMunicipalityEn(municipality.en().trim());
        action.setLatitude(latitude);
        action.setLongitude(longitude);
        action.setStartAt(startAt);
        action.setEndAt(endAt);
        action.setTimezone(timezone == null || timezone.isBlank() ? DEFAULT_TIMEZONE : timezone.trim());
        action.setCapacity(capacity);
        action.setUrgency(urgency);
        action.setRequiredEquipmentEl(requiredEquipment == null || requiredEquipment.el() == null
                ? List.of()
                : requiredEquipment.el());
        action.setRequiredEquipmentEn(requiredEquipment == null || requiredEquipment.en() == null
                ? List.of()
                : requiredEquipment.en());
    }
}
