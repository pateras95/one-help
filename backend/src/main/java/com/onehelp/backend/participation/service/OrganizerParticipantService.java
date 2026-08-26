package com.onehelp.backend.participation.service;

import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.participation.dto.OrganizerParticipantResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/** Organizer-only participant visibility, scoped to the caller's own organization. */
public interface OrganizerParticipantService {

    /**
     * @throws com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException
     *     if the caller has role ORGANIZER but no organization row (defensive)
     * @throws com.onehelp.backend.actions.exception.ActionNotFoundException
     *     if unknown, or not owned by this caller's organization (same 404 ownership
     *     policy as every other organizer-scoped Action endpoint)
     */
    PageResponse<OrganizerParticipantResponse> list(
            UUID organizerUserId, UUID actionId, ParticipationStatus status, Pageable pageable);
}
