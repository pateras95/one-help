package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.activity.service.ActivityLogService;
import com.onehelp.backend.notifications.service.NotificationService;
import java.util.HashMap;
import java.util.Map;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.ModerationTransitionRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationHistory;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.exception.ActionInvalidTransitionException;
import com.onehelp.backend.actions.exception.ActionModerationNotPendingException;
import com.onehelp.backend.actions.exception.ActionNotFoundException;
import com.onehelp.backend.actions.exception.ActionRejectionReasonRequiredException;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationHistoryRepository;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.actions.service.AdminActionService;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.exception.OrganizationNotFoundException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminActionServiceImpl implements AdminActionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ActionRepository actionRepository;
    private final ActionModerationRepository actionModerationRepository;
    private final ActionModerationHistoryRepository actionModerationHistoryRepository;
    private final OrganizationRepository organizationRepository;
    private final ActionMapper actionMapper;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;

    public AdminActionServiceImpl(
            ActionRepository actionRepository,
            ActionModerationRepository actionModerationRepository,
            ActionModerationHistoryRepository actionModerationHistoryRepository,
            OrganizationRepository organizationRepository,
            ActionMapper actionMapper,
            ActivityLogService activityLog,
            NotificationService notifications) {
        this.actionRepository = actionRepository;
        this.actionModerationRepository = actionModerationRepository;
        this.actionModerationHistoryRepository = actionModerationHistoryRepository;
        this.organizationRepository = organizationRepository;
        this.actionMapper = actionMapper;
        this.activityLog = activityLog;
        this.notifications = notifications;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrganizerActionResponse> list(
            ActionModerationStatus moderationStatus, ActionLifecycleStatus lifecycleStatus, String search, Pageable pageable) {
        Pageable clamped = pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        var page = actionRepository
                .searchForAdmin(moderationStatus, lifecycleStatus, normalizedSearch, clamped)
                .map(action -> actionMapper.toOrganizerResponse(action, moderationOf(action.getId())));
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizerActionResponse getById(UUID actionId) {
        Action action = actionRepository.findById(actionId).orElseThrow(ActionNotFoundException::new);
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    @Override
    public OrganizerActionResponse updateAdmin(UUID actionId, ActionUpdateRequest request) {
        Action action = actionRepository.findById(actionId).orElseThrow(ActionNotFoundException::new);
        ActionFieldApplier.apply(action, request);
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    @Override
    public OrganizerActionResponse moderate(UUID adminUserId, UUID actionId, ModerationTransitionRequest request) {
        Action action = actionRepository.findById(actionId).orElseThrow(ActionNotFoundException::new);
        ActionModeration moderation =
                actionModerationRepository.findByIdForUpdate(actionId).orElseThrow(ActionNotFoundException::new);

        ActionModerationStatus from = moderation.getStatus();
        ActionModerationStatus to = request.status();
        validateModerationTransition(from, to, request.reason());

        moderation.setStatus(to);
        moderation.setReviewedAt(Instant.now());
        moderation.setReviewedBy(adminUserId);
        moderation.setReason(to == ActionModerationStatus.REJECTED ? request.reason().trim() : null);

        actionModerationHistoryRepository.save(new ActionModerationHistory(
                UUID.randomUUID(), actionId, from, to, moderation.getReason(), adminUserId, Instant.now()));

        String type =
                switch (to) {
                    case APPROVED -> from == ActionModerationStatus.HIDDEN ? "ACTION_RESTORED" : "ACTION_APPROVED";
                    case REJECTED -> "ACTION_REJECTED";
                    default -> "ACTION_HIDDEN";
                };
        Map<String, Object> meta = new HashMap<>();
        meta.put("title", action.getTitleEl());
        meta.put("titleEn", action.getTitleEn());
        if (moderation.getReason() != null) {
            meta.put("reason", moderation.getReason());
        }
        activityLog.record(adminUserId, type, "ACTION", actionId, meta);
        organizationRepository.findById(action.getOrganizationId()).ifPresent(org ->
                notifications.notify(org.getOrganizerUserId(), type, meta, "/organizer/actions/" + actionId));

        return actionMapper.toOrganizerResponse(action, moderation);
    }

    @Override
    public OrganizerActionResponse changeStatus(UUID actionId, ActionTransitionRequest request) {
        Action action = actionRepository.findByIdForUpdate(actionId).orElseThrow(ActionNotFoundException::new);
        Organization organization = organizationRepository
                .findById(action.getOrganizationId())
                .orElseThrow(OrganizationNotFoundException::new);

        OrganizerActionServiceImpl.applyLifecycleTransition(action, organization, request.status());
        return actionMapper.toOrganizerResponse(action, moderationOf(action.getId()));
    }

    private ActionModeration moderationOf(UUID actionId) {
        return actionModerationRepository.findById(actionId).orElseThrow();
    }

    /**
     * domain-model-and-state-machines.md § ActionModerationStatus's transition
     * table. {@code action.moderationNotPending} is raised specifically for an
     * approve/reject attempted outside {@code PENDING_REVIEW} (the two decisions
     * that conclude an initial review); every other illegal transition (e.g.
     * {@code PENDING_REVIEW -> HIDDEN}, anything from the terminal {@code REJECTED})
     * raises the generic {@code action.invalidTransition}.
     */
    private static void validateModerationTransition(
            ActionModerationStatus from, ActionModerationStatus to, String reason) {
        switch (to) {
            case APPROVED -> {
                if (from != ActionModerationStatus.PENDING_REVIEW && from != ActionModerationStatus.HIDDEN) {
                    throw new ActionInvalidTransitionException();
                }
            }
            case REJECTED -> {
                if (from != ActionModerationStatus.PENDING_REVIEW) {
                    throw new ActionModerationNotPendingException();
                }
                if (reason == null || reason.isBlank()) {
                    throw new ActionRejectionReasonRequiredException();
                }
            }
            case HIDDEN -> {
                if (from != ActionModerationStatus.APPROVED) {
                    throw new ActionInvalidTransitionException();
                }
            }
            case PENDING_REVIEW -> throw new ActionInvalidTransitionException();
        }
    }
}
