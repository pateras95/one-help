package com.onehelp.backend.actions.dto;

import com.onehelp.backend.organizations.dto.LocalizedText;
import com.onehelp.backend.organizations.entity.OrganizationType;
import java.util.UUID;

/** Lightweight organization reference for {@code ActionSummaryResponse} list rows —
 * resolved live from the {@code organizations} table at read time, never a
 * denormalized copy stored on the action (closes the mock's own drift risk). */
public record OrganizationSummaryRef(UUID id, LocalizedText name, OrganizationType organizationType) {}
