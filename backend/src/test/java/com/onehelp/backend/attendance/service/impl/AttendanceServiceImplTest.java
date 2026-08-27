package com.onehelp.backend.attendance.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.dto.QrSessionResponse;
import com.onehelp.backend.attendance.dto.QrTokenValidationResponse;
import com.onehelp.backend.attendance.entity.Attendance;
import com.onehelp.backend.attendance.entity.AttendanceStatus;
import com.onehelp.backend.attendance.entity.CheckInMethod;
import com.onehelp.backend.attendance.entity.QrCheckInToken;
import com.onehelp.backend.attendance.exception.AttendanceActionNotJoinableException;
import com.onehelp.backend.attendance.exception.AttendanceAlreadyCheckedInException;
import com.onehelp.backend.attendance.exception.AttendanceExpiredTokenException;
import com.onehelp.backend.attendance.exception.AttendanceInvalidTokenException;
import com.onehelp.backend.attendance.exception.AttendanceNotCheckedInException;
import com.onehelp.backend.attendance.exception.AttendanceNotConfirmedException;
import com.onehelp.backend.attendance.exception.AttendanceNotOwnerException;
import com.onehelp.backend.attendance.exception.AttendanceOutsideCheckInWindowException;
import com.onehelp.backend.attendance.exception.AttendanceParticipationNotFoundException;
import com.onehelp.backend.attendance.exception.AttendanceQrSessionNotFoundException;
import com.onehelp.backend.attendance.mapper.AttendanceMapper;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.attendance.repository.QrCheckInTokenRepository;
import com.onehelp.backend.attendance.service.QrTokenService;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.entity.Participation;
import com.onehelp.backend.participation.entity.ParticipationStatus;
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

/**
 * Pure unit tests for {@link AttendanceServiceImpl} — {@link AttendanceEligibility} is
 * a package-private static helper (not mockable/injected), so eligibility-gate cases
 * are exercised by constructing real {@link Action}/{@link ActionModeration}/
 * {@link Organization} field values that satisfy or violate the rule directly, the
 * same way {@code ParticipationServiceImplTest} already does for the analogous
 * {@code requireJoinable} check.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceServiceImplTest {

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private QrCheckInTokenRepository qrCheckInTokenRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private ActionModerationRepository actionModerationRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private ActionMapper actionMapper;

    @Mock
    private QrTokenService qrTokenService;

    private final AttendanceMapper attendanceMapper = new AttendanceMapper();

    private AttendanceServiceImpl service;

    private final UUID userId = UUID.randomUUID();
    private final UUID actionId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID organizerId = UUID.randomUUID();
    private final UUID participationId = UUID.randomUUID();
    private final UUID tokenId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AttendanceServiceImpl(
                attendanceRepository,
                qrCheckInTokenRepository,
                participationRepository,
                actionRepository,
                actionModerationRepository,
                organizationRepository,
                actionMapper,
                attendanceMapper,
                qrTokenService);
    }

    // ---------------------------------------------------------------------
    // Fixtures
    // ---------------------------------------------------------------------

    /** PUBLISHED, APPROVED moderation, APPROVED organization, and {@code startAt} set
     * so "now" falls inside the QR check-in window (open 30 min before, closes 180 min
     * after). */
    private Action eligibleAction() {
        Action action = new Action(actionId, organizationId);
        action.setLifecycleStatus(ActionLifecycleStatus.PUBLISHED);
        action.setStartAt(Instant.now());
        return action;
    }

    private Organization approvedOrganization() {
        Organization organization = new Organization(organizationId, organizerId);
        organization.setStatus(OrganizationStatus.APPROVED);
        return organization;
    }

    private ActionModeration approvedModeration() {
        ActionModeration moderation = new ActionModeration(actionId);
        moderation.setStatus(ActionModerationStatus.APPROVED);
        return moderation;
    }

    private QrTokenService.QrTokenClaims validClaims() {
        return new QrTokenService.QrTokenClaims(actionId, organizerId, tokenId);
    }

    private QrCheckInToken currentQrRow(UUID currentTokenId) {
        QrCheckInToken row = new QrCheckInToken(actionId);
        row.setTokenId(currentTokenId);
        row.setIssuedAt(Instant.now());
        row.setExpiresAt(Instant.now().plusSeconds(600));
        row.setIssuedByOrganizerId(organizerId);
        return row;
    }

    private Participation confirmedParticipation() {
        Participation participation = new Participation(participationId, userId, actionId);
        participation.setStatus(ParticipationStatus.CONFIRMED);
        participation.setJoinedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        return participation;
    }

    /** Stubs the full QR-identity chain (action/current-row/organization) so a test
     * can focus purely on what happens after it — used by the checkInByQr happy path
     * and every eligibility/window/participation case below it. */
    private void stubValidQrIdentity(Action action, Organization organization) {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(tokenId)));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization));
    }

    // ---------------------------------------------------------------------
    // checkInByQr
    // ---------------------------------------------------------------------

    @Test
    void checkInByQrPropagatesAnInvalidToken() {
        when(qrTokenService.parse("bad-token")).thenThrow(new AttendanceInvalidTokenException());

        assertThatThrownBy(() -> service.checkInByQr(userId, "bad-token"))
                .isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void checkInByQrPropagatesAnExpiredToken() {
        when(qrTokenService.parse("expired-token")).thenThrow(new AttendanceExpiredTokenException());

        assertThatThrownBy(() -> service.checkInByQr(userId, "expired-token"))
                .isInstanceOf(AttendanceExpiredTokenException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheActionInTheClaimsDoesNotExist() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void checkInByQrThrowsWhenNoQrSessionRowExistsForTheAction() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheJtiNoLongerMatchesTheCurrentRowBecauseItWasRegenerated() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        // The current row now points at a DIFFERENT tokenId (a regenerate happened).
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(UUID.randomUUID())));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheOrganizerIdClaimDoesNotMatchTheActionsRealOrganization() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(tokenId)));
        Organization foreignOwner = new Organization(organizationId, UUID.randomUUID());
        foreignOwner.setStatus(OrganizationStatus.APPROVED);
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(foreignOwner));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheActionIsDraft() {
        Action draft = eligibleAction();
        draft.setLifecycleStatus(ActionLifecycleStatus.DRAFT);
        stubValidQrIdentity(draft, approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceActionNotJoinableException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheActionIsCancelled() {
        Action cancelled = eligibleAction();
        cancelled.setLifecycleStatus(ActionLifecycleStatus.CANCELLED);
        stubValidQrIdentity(cancelled, approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceActionNotJoinableException.class);
    }

    @Test
    void checkInByQrThrowsWhenModerationIsNotApproved() {
        stubValidQrIdentity(eligibleAction(), approvedOrganization());
        ActionModeration pending = new ActionModeration(actionId);
        pending.setStatus(ActionModerationStatus.PENDING_REVIEW);
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceActionNotJoinableException.class);
    }

    @Test
    void checkInByQrThrowsWhenTheOrganizationIsNotApproved() {
        Organization suspended = new Organization(organizationId, organizerId);
        suspended.setStatus(OrganizationStatus.SUSPENDED);
        stubValidQrIdentity(eligibleAction(), suspended);
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceActionNotJoinableException.class);
    }

    @Test
    void checkInByQrThrowsWhenOutsideTheCheckInWindow() {
        Action farFuture = eligibleAction();
        farFuture.setStartAt(Instant.now().plus(10, ChronoUnit.DAYS));
        stubValidQrIdentity(farFuture, approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceOutsideCheckInWindowException.class);
    }

    @Test
    void checkInByQrThrowsWhenNoConfirmedParticipationExists() {
        stubValidQrIdentity(eligibleAction(), approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceNotConfirmedException.class);
    }

    @Test
    void checkInByQrThrowsWhenAlreadyCheckedIn() {
        stubValidQrIdentity(eligibleAction(), approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        Participation participation = confirmedParticipation();
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.of(participation));
        when(participationRepository.findByIdForUpdate(participationId)).thenReturn(Optional.of(participation));
        when(attendanceRepository.existsByParticipationId(participationId)).thenReturn(true);

        assertThatThrownBy(() -> service.checkInByQr(userId, "token"))
                .isInstanceOf(AttendanceAlreadyCheckedInException.class);
    }

    @Test
    void checkInByQrSucceedsAndNeverExposesRecordedByToTheVolunteersOwnView() {
        stubValidQrIdentity(eligibleAction(), approvedOrganization());
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        Participation participation = confirmedParticipation();
        when(participationRepository.findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(Optional.of(participation));
        when(participationRepository.findByIdForUpdate(participationId)).thenReturn(Optional.of(participation));
        when(attendanceRepository.existsByParticipationId(participationId)).thenReturn(false);
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));

        AttendanceResponse response = service.checkInByQr(userId, "token");

        assertThat(response.participationId()).isEqualTo(participationId);
        assertThat(response.actionId()).isEqualTo(actionId);
        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.status()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(response.checkInMethod()).isEqualTo(CheckInMethod.QR);
        assertThat(response.checkedInAt()).isNotNull();
        assertThat(response.recordedByOrganizerId()).isNull();
    }

    // ---------------------------------------------------------------------
    // checkInManually
    // ---------------------------------------------------------------------

    private void stubOwnOrganization(Organization organization) {
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(organization));
    }

    @Test
    void checkInManuallyThrowsWhenTheParticipationIsUnknown() {
        stubOwnOrganization(approvedOrganization());
        when(participationRepository.findById(participationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkInManually(organizerId, participationId))
                .isInstanceOf(AttendanceParticipationNotFoundException.class);
    }

    @Test
    void checkInManuallyThrowsWhenTheActionBelongsToAnotherOrganization() {
        stubOwnOrganization(approvedOrganization());
        Participation participation = confirmedParticipation();
        when(participationRepository.findById(participationId)).thenReturn(Optional.of(participation));
        Action foreignAction = eligibleAction();
        foreignAction.setOrganizationId(UUID.randomUUID());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(foreignAction));

        assertThatThrownBy(() -> service.checkInManually(organizerId, participationId))
                .isInstanceOf(AttendanceNotOwnerException.class);
    }

    @Test
    void checkInManuallyThrowsWhenTheParticipationIsNotConfirmed() {
        stubOwnOrganization(approvedOrganization());
        Participation cancelled = confirmedParticipation();
        cancelled.setStatus(ParticipationStatus.CANCELLED);
        cancelled.setCancelledAt(Instant.now());
        when(participationRepository.findById(participationId)).thenReturn(Optional.of(cancelled));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));

        assertThatThrownBy(() -> service.checkInManually(organizerId, participationId))
                .isInstanceOf(AttendanceNotConfirmedException.class);
    }

    @Test
    void checkInManuallyThrowsWhenTheActionIsNotEligible() {
        stubOwnOrganization(approvedOrganization());
        when(participationRepository.findById(participationId)).thenReturn(Optional.of(confirmedParticipation()));
        Action cancelledAction = eligibleAction();
        cancelledAction.setLifecycleStatus(ActionLifecycleStatus.CANCELLED);
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(cancelledAction));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));

        assertThatThrownBy(() -> service.checkInManually(organizerId, participationId))
                .isInstanceOf(AttendanceActionNotJoinableException.class);
    }

    @Test
    void checkInManuallyThrowsWhenAlreadyCheckedIn() {
        stubOwnOrganization(approvedOrganization());
        Participation participation = confirmedParticipation();
        when(participationRepository.findById(participationId)).thenReturn(Optional.of(participation));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(participationRepository.findByIdForUpdate(participationId)).thenReturn(Optional.of(participation));
        when(attendanceRepository.existsByParticipationId(participationId)).thenReturn(true);

        assertThatThrownBy(() -> service.checkInManually(organizerId, participationId))
                .isInstanceOf(AttendanceAlreadyCheckedInException.class);
    }

    /** Manual check-in never enforces the QR check-in window (ADR-11) — an action far
     * outside the window still succeeds here, proving the window gate is structurally
     * never called on this path (only {@link AttendanceEligibility#requireCheckInEligible}
     * is, never {@code requireWithinCheckInWindow}). */
    @Test
    void checkInManuallySucceedsOutsideTheQrCheckInWindowAndPopulatesRecordedBy() {
        stubOwnOrganization(approvedOrganization());
        Participation participation = confirmedParticipation();
        when(participationRepository.findById(participationId)).thenReturn(Optional.of(participation));
        Action farFuture = eligibleAction();
        farFuture.setStartAt(Instant.now().plus(30, ChronoUnit.DAYS));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(farFuture));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        when(participationRepository.findByIdForUpdate(participationId)).thenReturn(Optional.of(participation));
        when(attendanceRepository.existsByParticipationId(participationId)).thenReturn(false);
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));

        AttendanceResponse response = service.checkInManually(organizerId, participationId);

        assertThat(response.status()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(response.checkInMethod()).isEqualTo(CheckInMethod.MANUAL);
        assertThat(response.recordedByOrganizerId()).isEqualTo(organizerId);
    }

    // ---------------------------------------------------------------------
    // checkOut
    // ---------------------------------------------------------------------

    private Attendance checkedInAttendance() {
        Attendance attendance =
                new Attendance(UUID.randomUUID(), participationId, actionId, userId, CheckInMethod.MANUAL);
        attendance.setStatus(AttendanceStatus.CHECKED_IN);
        attendance.setCheckedInAt(Instant.now().minus(1, ChronoUnit.HOURS));
        attendance.setRecordedByOrganizerId(organizerId);
        return attendance;
    }

    @Test
    void checkOutThrowsWhenTheAttendanceIsUnknown() {
        stubOwnOrganization(approvedOrganization());
        UUID attendanceId = UUID.randomUUID();
        when(attendanceRepository.findByIdForUpdate(attendanceId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkOut(organizerId, attendanceId))
                .isInstanceOf(AttendanceNotCheckedInException.class);
    }

    @Test
    void checkOutThrowsWhenTheActionBelongsToAnotherOrganization() {
        stubOwnOrganization(approvedOrganization());
        Attendance attendance = checkedInAttendance();
        when(attendanceRepository.findByIdForUpdate(attendance.getId())).thenReturn(Optional.of(attendance));
        Action foreignAction = eligibleAction();
        foreignAction.setOrganizationId(UUID.randomUUID());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(foreignAction));

        assertThatThrownBy(() -> service.checkOut(organizerId, attendance.getId()))
                .isInstanceOf(AttendanceNotOwnerException.class);
    }

    @Test
    void checkOutThrowsWhenAlreadyCheckedOut() {
        stubOwnOrganization(approvedOrganization());
        Attendance attendance = checkedInAttendance();
        attendance.setStatus(AttendanceStatus.CHECKED_OUT);
        attendance.setCheckedOutAt(Instant.now());
        when(attendanceRepository.findByIdForUpdate(attendance.getId())).thenReturn(Optional.of(attendance));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));

        assertThatThrownBy(() -> service.checkOut(organizerId, attendance.getId()))
                .isInstanceOf(AttendanceNotCheckedInException.class);
    }

    @Test
    void checkOutFlipsStatusAndStampsCheckedOutAt() {
        stubOwnOrganization(approvedOrganization());
        Attendance attendance = checkedInAttendance();
        when(attendanceRepository.findByIdForUpdate(attendance.getId())).thenReturn(Optional.of(attendance));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));

        AttendanceResponse response = service.checkOut(organizerId, attendance.getId());

        assertThat(response.status()).isEqualTo(AttendanceStatus.CHECKED_OUT);
        assertThat(response.checkedOutAt()).isNotNull();
        assertThat(attendance.getStatus()).isEqualTo(AttendanceStatus.CHECKED_OUT);
        assertThat(attendance.getCheckedOutAt()).isNotNull();
    }

    // ---------------------------------------------------------------------
    // generateQrSession / getActiveQrSession
    // ---------------------------------------------------------------------

    @Test
    void generateQrSessionThrowsWhenTheActionBelongsToAnotherOrganization() {
        stubOwnOrganization(approvedOrganization());
        Action foreignAction = eligibleAction();
        foreignAction.setOrganizationId(UUID.randomUUID());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(foreignAction));

        assertThatThrownBy(() -> service.generateQrSession(organizerId, actionId))
                .isInstanceOf(AttendanceNotOwnerException.class);
    }

    @Test
    void generateQrSessionThrowsWhenTheActionDoesNotExistAtAll() {
        stubOwnOrganization(approvedOrganization());
        when(actionRepository.findById(actionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generateQrSession(organizerId, actionId))
                .isInstanceOf(AttendanceNotOwnerException.class);
    }

    @Test
    void generateQrSessionSucceedsAndUpsertsTheCurrentTokenRow() {
        stubOwnOrganization(approvedOrganization());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(approvedModeration()));
        Instant expiresAt = Instant.now().plusSeconds(600);
        when(qrTokenService.issue(actionId, organizerId))
                .thenReturn(new QrTokenService.IssuedQrToken("signed-jwt", tokenId, Instant.now(), expiresAt));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.empty());
        when(qrCheckInTokenRepository.save(any(QrCheckInToken.class))).thenAnswer(inv -> inv.getArgument(0));

        QrSessionResponse response = service.generateQrSession(organizerId, actionId);

        assertThat(response.token()).isEqualTo("signed-jwt");
        assertThat(response.expiresAt()).isEqualTo(expiresAt);
        verify(qrCheckInTokenRepository).save(any(QrCheckInToken.class));
    }

    @Test
    void getActiveQrSessionThrowsWhenTheActionBelongsToAnotherOrganization() {
        stubOwnOrganization(approvedOrganization());
        Action foreignAction = eligibleAction();
        foreignAction.setOrganizationId(UUID.randomUUID());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(foreignAction));

        assertThatThrownBy(() -> service.getActiveQrSession(organizerId, actionId))
                .isInstanceOf(AttendanceNotOwnerException.class);
    }

    /** Documented, intentional behavior — the raw JWT is never persisted, so a GET can
     * never resolve a previously-issued session even immediately after a successful
     * generate call. This is not a bug; see {@code AttendanceServiceImpl
     * .getActiveQrSession}'s own Javadoc. */
    @Test
    void getActiveQrSessionAlwaysThrowsNotFoundOnceOwnershipPasses() {
        stubOwnOrganization(approvedOrganization());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));

        assertThatThrownBy(() -> service.getActiveQrSession(organizerId, actionId))
                .isInstanceOf(AttendanceQrSessionNotFoundException.class);

        verify(qrCheckInTokenRepository, never()).findById(any());
    }

    // ---------------------------------------------------------------------
    // validateToken
    // ---------------------------------------------------------------------

    @Test
    void validateTokenPropagatesAnInvalidToken() {
        when(qrTokenService.parse("bad-token")).thenThrow(new AttendanceInvalidTokenException());

        assertThatThrownBy(() -> service.validateToken("bad-token")).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void validateTokenPropagatesAnExpiredToken() {
        when(qrTokenService.parse("expired-token")).thenThrow(new AttendanceExpiredTokenException());

        assertThatThrownBy(() -> service.validateToken("expired-token"))
                .isInstanceOf(AttendanceExpiredTokenException.class);
    }

    @Test
    void validateTokenThrowsWhenTheJtiNoLongerMatchesTheCurrentRow() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(UUID.randomUUID())));

        assertThatThrownBy(() -> service.validateToken("token")).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void validateTokenThrowsWhenTheOrganizerIdClaimDoesNotMatch() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(eligibleAction()));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(tokenId)));
        Organization foreignOwner = new Organization(organizationId, UUID.randomUUID());
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(foreignOwner));

        assertThatThrownBy(() -> service.validateToken("token")).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void validateTokenSucceedsAndReturnsTheActionSummary() {
        when(qrTokenService.parse("token")).thenReturn(validClaims());
        Action action = eligibleAction();
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(qrCheckInTokenRepository.findById(actionId)).thenReturn(Optional.of(currentQrRow(tokenId)));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(approvedOrganization()));
        ActionSummaryResponse summary = new ActionSummaryResponse(
                actionId, null, null, null, null, null, null, null, null, null, null, null, 0, null, null, null);
        when(actionMapper.toSummaryFromAction(action)).thenReturn(summary);

        QrTokenValidationResponse response = service.validateToken("token");

        assertThat(response.action()).isSameAs(summary);
    }
}
