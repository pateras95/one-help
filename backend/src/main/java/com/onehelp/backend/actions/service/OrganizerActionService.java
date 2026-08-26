package com.onehelp.backend.actions.service;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.common.web.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Organizer-only action management, scoped to the caller's own organization
 * (resolved from the authenticated principal — never a client-supplied organization
 * or organizer id).
 */
public interface OrganizerActionService {

    PageResponse<OrganizerActionResponse> list(UUID organizerUserId, ActionLifecycleStatus status, Pageable pageable);

    /** @throws com.onehelp.backend.actions.exception.ActionNotFoundException
     *     if unknown, or not owned by this caller's organization */
    OrganizerActionResponse getById(UUID organizerUserId, UUID actionId);

    /**
     * @throws com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException
     *     if the caller has role ORGANIZER but no organization row (defensive)
     * @throws com.onehelp.backend.actions.exception.ActionOrganizationSuspendedException if suspended
     * @throws com.onehelp.backend.actions.exception.ActionOrganizationNotApprovedException
     *     if publishing while not approved
     */
    OrganizerActionResponse create(UUID organizerUserId, ActionCreateRequest request);

    /** @throws com.onehelp.backend.actions.exception.ActionNotFoundException
     *     if unknown, or not owned by this caller's organization
     * @throws com.onehelp.backend.actions.exception.ActionOrganizationSuspendedException if suspended
     * @throws com.onehelp.backend.actions.exception.ActionCapacityBelowConfirmedException
     *     if capacity is lowered below the confirmed-participant count */
    OrganizerActionResponse update(UUID organizerUserId, UUID actionId, ActionUpdateRequest request);

    /**
     * @throws com.onehelp.backend.actions.exception.ActionInvalidTransitionException if illegal
     * @throws com.onehelp.backend.actions.exception.ActionOrganizationSuspendedException if suspended
     * @throws com.onehelp.backend.actions.exception.ActionOrganizationNotApprovedException
     *     if transitioning to PUBLISHED while not approved
     * @throws com.onehelp.backend.actions.exception.ActionDateInPastException
     *     if republishing (CLOSED to PUBLISHED) after startAt has passed
     */
    OrganizerActionResponse changeStatus(UUID organizerUserId, UUID actionId, ActionTransitionRequest request);
}
