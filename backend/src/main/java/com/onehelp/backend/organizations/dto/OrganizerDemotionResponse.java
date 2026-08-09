package com.onehelp.backend.organizations.dto;

/**
 * {@code POST /organizations/me/demote}, {@code POST /admin/organizations/{id}/demote}
 * (rest-api-design.md). {@code actionsRemoved} is the real count of the
 * organization's actions deleted by the cascade (computed before the delete, since the
 * rows are gone afterward) — see {@code OrganizerDemotionServiceImpl}.
 */
public record OrganizerDemotionResponse(LocalizedText organizationName, int actionsRemoved) {}
