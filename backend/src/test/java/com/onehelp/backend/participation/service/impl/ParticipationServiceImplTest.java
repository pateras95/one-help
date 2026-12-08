package com.onehelp.backend.participation.service.impl;

import com.onehelp.backend.users.repository.UserRepository;
import com.onehelp.backend.notifications.service.NotificationService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.attendance.mapper.AttendanceMapper;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.dto.ParticipationResponse;
import com.onehelp.backend.participation.entity.Participation;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.exception.ParticipationActionClosedException;
import com.onehelp.backend.participation.exception.ParticipationActionFullException;
import com.onehelp.backend.participation.exception.ParticipationActionNotFoundException;
import com.onehelp.backend.participation.exception.ParticipationActionNotModeratedException;
import com.onehelp.backend.participation.exception.ParticipationAlreadyJoinedException;
import com.onehelp.backend.participation.exception.ParticipationNotFoundException;
import com.onehelp.backend.participation.exception.ParticipationOrganizationNotApprovedException;
import com.onehelp.backend.participation.mapper.ParticipationMapper;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notifications;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private ActionModerationRepository actionModerationRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private ActionMapper actionMapper;

    private final ParticipationMapper participationMapper = new ParticipationMapper();
    private final AttendanceMapper attendanceMapper = new AttendanceMapper();

    private ParticipationServiceImpl service;

    private final UUID userId = UUID.randomUUID();
    private final UUID actionId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ParticipationServiceImpl(
                participationRepository,
                actionRepository,
                actionModerationRepository,
                organizationRepository,
                attendanceRepository,
                actionMapper,
                participationMapper,
                attendanceMapper,
                userRepository,
                notifications);
    }

    private Action joinableAction(int capacity) {
        Action action = new Action(actionId, organizationId);
        action.setLifecycleStatus(ActionLifecycleStatus.PUBLISHED);
        action.setStartAt(Instant.now().plus(7, ChronoUnit.DAYS));
        action.setCapacity(capacity);
        return action;
    }

    private Organization approvedOrganization() {
        Organization organization = new Organization(organizationId, UUID.randomUUID());
        organization.setStatus(OrganizationStatus.APPROVED);
        return organization;
    }

    private ActionModeration approvedModeration() {
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.APPROVED);
        return moderation;
    }

    @Test
    void joinThrowsWhenActionDoesNotExist() {
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.join(userId, actionId))
                .isInstanceOf(ParticipationActionNotFoundException.class);
    }

    @Test
    void joinThrowsWhenActionIsDraft() {
        Action action = joinableAction(10);
        action.setLifecycleStatus(ActionLifecycleStatus.DRAFT);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.join(userId, actionId))
                .isInstanceOf(ParticipationActionNotFoundException.class);
    }

    @Test
    void joinThrowsWhenActionIsClosed() {
        Action action = joinableAction(10);
        action.setLifecycleStatus(ActionLifecycleStatus.CLOSED);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.join(userId, actionId)).isInstanceOf(ParticipationActionClosedException.class);
    }

    @Test
    void joinThrowsWhenActionIsCancelled() {
        Action action = joinableAction(10);
        action.setLifecycleStatus(ActionLifecycleStatus.CANCELLED);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.join(userId, actionId)).isInstanceOf(ParticipationActionClosedException.class);
    }

    @Test
    void joinThrowsWhenActionStartDateHasPassed() {
        Action action = joinableAction(10);
        action.setStartAt(Instant.now().minus(1, ChronoUnit.DAYS));
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.join(userId, actionId)).isInstanceOf(ParticipationActionClosedException.class);
    }

    @Test
    void joinThrowsWhenModerationIsNotApproved() {
        Action action = joinableAction(10);
        ActionModeration pending = new ActionModeration(actionId);
        pending.setStatus(ActionModerationStatus.PENDING_REVIEW);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.join(userId, actionId))
                .isInstanceOf(ParticipationActionNotModeratedException.class);
    }

    @Test
    void joinThrowsWhenOrganizationIsNotApproved() {
        Action action = joinableAction(10);
        Organization suspended = new Organization(organizationId, UUID.randomUUID());
        suspended.setStatus(OrganizationStatus.SUSPENDED);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> service.join(userId, actionId))
                .isInstanceOf(ParticipationOrganizationNotApprovedException.class);
    }

    @Test
    void joinThrowsWhenAlreadyConfirmed() {
        Action action = joinableAction(10);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(approvedOrganization()));
        when(participationRepository.existsByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(true);

        assertThatThrownBy(() -> service.join(userId, actionId)).isInstanceOf(ParticipationAlreadyJoinedException.class);
    }

    @Test
    void joinThrowsWhenActionIsFull() {
        Action action = joinableAction(2);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(approvedOrganization()));
        when(participationRepository.existsByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(false);
        when(participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(2L);

        assertThatThrownBy(() -> service.join(userId, actionId)).isInstanceOf(ParticipationActionFullException.class);
    }

    @Test
    void joinSucceedsWhenEverythingIsEligible() {
        Action action = joinableAction(2);
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(approvedOrganization()));
        when(participationRepository.existsByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(false);
        when(participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(1L);
        when(participationRepository.save(any(Participation.class))).thenAnswer(inv -> inv.getArgument(0));

        ParticipationResponse response = service.join(userId, actionId);

        assertThat(response.actionId()).isEqualTo(actionId);
        assertThat(response.status()).isEqualTo(ParticipationStatus.CONFIRMED);
        assertThat(response.joinedAt()).isNotNull();
        assertThat(response.cancelledAt()).isNull();
    }

    @Test
    void cancelThrowsWhenNoConfirmedParticipationExists() {
        when(participationRepository.findForUpdate(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(userId, actionId)).isInstanceOf(ParticipationNotFoundException.class);
    }

    @Test
    void cancelMarksTheParticipationCancelled() {
        Participation participation = new Participation(UUID.randomUUID(), userId, actionId);
        participation.setJoinedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        when(participationRepository.findForUpdate(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.of(participation));

        ParticipationResponse response = service.cancel(userId, actionId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.CANCELLED);
        assertThat(response.cancelledAt()).isNotNull();
        assertThat(participation.getStatus()).isEqualTo(ParticipationStatus.CANCELLED);
    }

    @Test
    void getCurrentPrefersConfirmedOverCancelled() {
        Participation confirmed = new Participation(UUID.randomUUID(), userId, actionId);
        confirmed.setJoinedAt(Instant.now());
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.of(confirmed));

        ParticipationResponse response = service.getCurrent(userId, actionId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.CONFIRMED);
    }

    @Test
    void getCurrentFallsBackToMostRecentCancellation() {
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.empty());
        Participation cancelled = new Participation(UUID.randomUUID(), userId, actionId);
        cancelled.setStatus(ParticipationStatus.CANCELLED);
        cancelled.setCancelledAt(Instant.now());
        when(participationRepository.findTopByUserIdAndActionIdAndStatusOrderByCancelledAtDesc(
                        userId, actionId, ParticipationStatus.CANCELLED))
                .thenReturn(Optional.of(cancelled));

        ParticipationResponse response = service.getCurrent(userId, actionId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.CANCELLED);
    }

    @Test
    void getCurrentThrowsWhenNothingExists() {
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.empty());
        when(participationRepository.findTopByUserIdAndActionIdAndStatusOrderByCancelledAtDesc(
                        userId, actionId, ParticipationStatus.CANCELLED))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCurrent(userId, actionId)).isInstanceOf(ParticipationNotFoundException.class);
    }
}
