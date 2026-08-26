package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.exception.ActionCapacityBelowConfirmedException;
import com.onehelp.backend.actions.exception.ActionDateInPastException;
import com.onehelp.backend.actions.exception.ActionInvalidTransitionException;
import com.onehelp.backend.actions.exception.ActionNotFoundException;
import com.onehelp.backend.actions.exception.ActionOrganizationNotApprovedException;
import com.onehelp.backend.actions.exception.ActionOrganizationSuspendedException;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.actions.service.OrganizerActionService;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrganizerActionServiceImpl implements OrganizerActionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ActionRepository actionRepository;
    private final ActionModerationRepository actionModerationRepository;
    private final OrganizationRepository organizationRepository;
    private final ParticipationRepository participationRepository;
    private final ActionMapper actionMapper;

    public OrganizerActionServiceImpl(
            ActionRepository actionRepository,
            ActionModerationRepository actionModerationRepository,
            OrganizationRepository organizationRepository,
            ParticipationRepository participationRepository,
            ActionMapper actionMapper) {
        this.actionRepository = actionRepository;
        this.actionModerationRepository = actionModerationRepository;
        this.organizationRepository = organizationRepository;
        this.participationRepository = participationRepository;
        this.actionMapper = actionMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrganizerActionResponse> list(
            UUID organizerUserId, ActionLifecycleStatus status, Pageable pageable) {
        Organization organization = requireOwnOrganization(organizerUserId);
        Pageable clamped = pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
        var page = actionRepository
                .findForOrganizer(organization.getId(), status, clamped)
                .map(action -> actionMapper.toOrganizerResponse(action, moderationOf(action.getId())));
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizerActionResponse getById(UUID organizerUserId, UUID actionId) {
        Organization organization = requireOwnOrganization(organizerUserId);
        Action action = loadOwned(organization.getId(), actionId);
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    @Override
    public OrganizerActionResponse create(UUID organizerUserId, ActionCreateRequest request) {
        Organization organization = requireOwnOrganization(organizerUserId);
        checkGate(organization, request.lifecycleStatus());

        Action action = new Action(UUID.randomUUID(), organization.getId());
        ActionFieldApplier.apply(action, request);
        action.setLifecycleStatus(request.lifecycleStatus());
        action = actionRepository.save(action);

        ActionModeration moderation = new ActionModeration(action.getId());
        moderation = actionModerationRepository.save(moderation);

        return actionMapper.toOrganizerResponse(action, moderation);
    }

    @Override
    public OrganizerActionResponse update(UUID organizerUserId, UUID actionId, ActionUpdateRequest request) {
        Organization organization = requireOwnOrganization(organizerUserId);
        Action action = loadOwned(organization.getId(), actionId);
        if (organization.getStatus() == OrganizationStatus.SUSPENDED) {
            throw new ActionOrganizationSuspendedException();
        }
        requireCapacityNotBelowConfirmed(action.getId(), request.capacity());

        ActionFieldApplier.apply(action, request);
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    @Override
    public OrganizerActionResponse changeStatus(UUID organizerUserId, UUID actionId, ActionTransitionRequest request) {
        Organization organization = requireOwnOrganization(organizerUserId);
        Action action = actionRepository
                .findByIdForUpdate(actionId)
                .filter(candidate -> candidate.getOrganizationId().equals(organization.getId()))
                .orElseThrow(ActionNotFoundException::new);

        applyLifecycleTransition(action, organization, request.status());
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    /** Shared by both the organizer- and admin-initiated status-change paths
     * (transactions-and-integrity.md — "the single implementation" both delegate
     * into). */
    static void applyLifecycleTransition(Action action, Organization organization, ActionLifecycleStatus target) {
        if (!ActionLifecycleTransitions.isAllowed(action.getLifecycleStatus(), target)) {
            throw new ActionInvalidTransitionException();
        }
        if (organization.getStatus() == OrganizationStatus.SUSPENDED) {
            throw new ActionOrganizationSuspendedException();
        }
        if (target == ActionLifecycleStatus.PUBLISHED && organization.getStatus() != OrganizationStatus.APPROVED) {
            throw new ActionOrganizationNotApprovedException();
        }
        if (action.getLifecycleStatus() == ActionLifecycleStatus.CLOSED
                && target == ActionLifecycleStatus.PUBLISHED
                && !action.getStartAt().isAfter(Instant.now())) {
            throw new ActionDateInPastException();
        }
        action.setLifecycleStatus(target);
    }

    private Organization requireOwnOrganization(UUID organizerUserId) {
        return organizationRepository
                .findByOrganizerUserId(organizerUserId)
                .orElseThrow(OrganizerOrganizationMissingException::new);
    }

    /** Direct ids never establish ownership (security-and-authentication.md) — an
     * action that exists but belongs to a different organization is 404, not 403. */
    private Action loadOwned(UUID organizationId, UUID actionId) {
        Action action = actionRepository.findById(actionId).orElseThrow(ActionNotFoundException::new);
        if (!action.getOrganizationId().equals(organizationId)) {
            throw new ActionNotFoundException();
        }
        return action;
    }

    private ActionModeration moderationOf(UUID actionId) {
        return actionModerationRepository.findById(actionId).orElseThrow();
    }

    /** checkOrganizationGate() ported verbatim from the mock: SUSPENDED blocks any
     * mutation; PENDING/REJECTED blocks only a PUBLISHED target (structurally
     * unreachable for a real ORGANIZER today — ADR-4/ADR-8's coupling means their
     * organization is always APPROVED or SUSPENDED — kept for defensive parity with
     * the approved design). */
    private void checkGate(Organization organization, ActionLifecycleStatus targetStatus) {
        if (organization.getStatus() == OrganizationStatus.SUSPENDED) {
            throw new ActionOrganizationSuspendedException();
        }
        if (targetStatus == ActionLifecycleStatus.PUBLISHED && organization.getStatus() != OrganizationStatus.APPROVED) {
            throw new ActionOrganizationNotApprovedException();
        }
    }

    private void requireCapacityNotBelowConfirmed(UUID actionId, int capacity) {
        long confirmedCount = participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED);
        if (capacity < confirmedCount) {
            throw new ActionCapacityBelowConfirmedException();
        }
    }
}
