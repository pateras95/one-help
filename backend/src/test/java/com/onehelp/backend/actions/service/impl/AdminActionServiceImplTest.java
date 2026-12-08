package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.activity.service.ActivityLogService;
import com.onehelp.backend.notifications.service.NotificationService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.onehelp.backend.actions.dto.ModerationTransitionRequest;
import com.onehelp.backend.actions.entity.Action;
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
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminActionServiceImplTest {

    @Mock
    private ActivityLogService activityLog;

    @Mock
    private NotificationService notifications;

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private ActionModerationRepository actionModerationRepository;

    @Mock
    private ActionModerationHistoryRepository actionModerationHistoryRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private ActionMapper actionMapper;

    private AdminActionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AdminActionServiceImpl(
                actionRepository,
                actionModerationRepository,
                actionModerationHistoryRepository,
                organizationRepository,
                actionMapper,
                activityLog,
                notifications);
    }

    @Test
    void moderateThrowsWhenActionUnknown() {
        UUID actionId = UUID.randomUUID();
        when(actionRepository.findById(actionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.moderate(
                        UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null)))
                .isInstanceOf(ActionNotFoundException.class);
    }

    @Test
    void approveRequiresPendingReview() {
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.REJECTED);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        assertThatThrownBy(() -> service.moderate(
                        UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null)))
                .isInstanceOf(ActionInvalidTransitionException.class);
    }

    @Test
    void rejectRequiresPendingReview() {
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.APPROVED);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        assertThatThrownBy(() -> service.moderate(
                        UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.REJECTED, "reason")))
                .isInstanceOf(ActionModerationNotPendingException.class);
    }

    @Test
    void rejectRequiresANonBlankReason() {
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.PENDING_REVIEW);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        assertThatThrownBy(() -> service.moderate(
                        UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.REJECTED, "  ")))
                .isInstanceOf(ActionRejectionReasonRequiredException.class);
    }

    @Test
    void approveFromPendingReviewSucceedsAndRecordsHistory() {
        UUID actionId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.PENDING_REVIEW);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        service.moderate(adminId, actionId, new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null));

        assertThat(moderation.getStatus()).isEqualTo(ActionModerationStatus.APPROVED);
        assertThat(moderation.getReviewedBy()).isEqualTo(adminId);
        assertThat(moderation.getReviewedAt()).isNotNull();

        ArgumentCaptor<ActionModerationHistory> captor = ArgumentCaptor.forClass(ActionModerationHistory.class);
        verify(actionModerationHistoryRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(ActionModerationStatus.PENDING_REVIEW);
        assertThat(captor.getValue().getToStatus()).isEqualTo(ActionModerationStatus.APPROVED);
    }

    @Test
    void hideRequiresApproved() {
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.PENDING_REVIEW);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        assertThatThrownBy(() -> service.moderate(
                        UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.HIDDEN, null)))
                .isInstanceOf(ActionInvalidTransitionException.class);
    }

    @Test
    void restoreFromHiddenSucceeds() {
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID());
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.HIDDEN);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(moderation));

        service.moderate(UUID.randomUUID(), actionId, new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null));

        assertThat(moderation.getStatus()).isEqualTo(ActionModerationStatus.APPROVED);
    }
}
