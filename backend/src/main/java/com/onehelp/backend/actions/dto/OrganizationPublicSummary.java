package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.organizations.dto.LocalizedText;
import com.onehelp.backend.organizations.entity.OrganizationType;
import java.util.Set;
import java.util.UUID;

/**
 * Public-safe organization subset, resolved live from the real {@code organizations}
 * table at read time — never a denormalized copy stored on the action (closes the
 * mock's "stored translated organization name on the action" drift risk). Deliberately
 * excludes {@code organizerUserId}, {@code supportingMessage}, {@code rejectionReason},
 * {@code reviewedBy}, and every other internal admin-only field
 * (domain-model-and-state-machines.md § Public vs. private data).
 */
public record OrganizationPublicSummary(
        UUID id,
        LocalizedText name,
        LocalizedText description,
        OrganizationType organizationType,
        String contactEmail,
        String phone,
        String website,
        String municipality,
        Set<ActionCategory> categories) {}
