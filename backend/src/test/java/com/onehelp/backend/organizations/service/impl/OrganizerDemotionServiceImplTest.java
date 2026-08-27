package com.onehelp.backend.organizations.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.attendance.repository.QrCheckInTokenRepository;
import com.onehelp.backend.auth.service.RefreshTokenService;
import com.onehelp.backend.organizations.dto.OrganizerDemotionResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import com.onehelp.backend.users.entity.User;
import com.onehelp.backend.users.entity.UserRole;
import com.onehelp.backend.users.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pure unit tests for the single shared demotion cascade
 * (transactions-and-integrity.md § Organizer demotion cascade). The real-MySQL
 * integration test additionally proves the end-to-end effect (organization gone, role
 * reset, login blocked until re-authentication) — this class proves the service-level
 * logic in isolation.
 */
@ExtendWith(MockitoExtension.class)
class OrganizerDemotionServiceImplTest {

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private QrCheckInTokenRepository qrCheckInTokenRepository;

    @Mock
    private RefreshTokenService refreshTokenService;

    private OrganizerDemotionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrganizerDemotionServiceImpl(
                organizationRepository,
                userRepository,
                actionRepository,
                participationRepository,
                attendanceRepository,
                qrCheckInTokenRepository,
                refreshTokenService);
    }

    @Test
    void demoteThrowsWhenNoOrganizationExists() {
        UUID organizerUserId = UUID.randomUUID();
        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.demote(organizerUserId, organizerUserId))
                .isInstanceOf(OrganizerOrganizationMissingException.class);
    }

    @Test
    void demoteDeletesTheOrganizationResetsRoleAndRevokesTokens() {
        UUID organizerUserId = UUID.randomUUID();
        Organization organization = new Organization(UUID.randomUUID(), organizerUserId);
        organization.setNameEl("Ελπίδα");
        organization.setNameEn("Hope");
        User organizer = new User(organizerUserId, "Org", "Anizer", "org@onehelp.local", "hash");
        organizer.setRole(UserRole.ORGANIZER);

        List<Action> ownedActions = List.of(
                new Action(UUID.randomUUID(), organization.getId()),
                new Action(UUID.randomUUID(), organization.getId()),
                new Action(UUID.randomUUID(), organization.getId()));

        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId))
                .thenReturn(Optional.of(organization));
        when(userRepository.findById(organizerUserId)).thenReturn(Optional.of(organizer));
        when(actionRepository.findByOrganizationId(organization.getId())).thenReturn(ownedActions);
        when(actionRepository.countByOrganizationId(organization.getId())).thenReturn(3L);

        OrganizerDemotionResponse response = service.demote(organizerUserId, organizerUserId);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> actionIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(participationRepository).deleteByActionIdIn(actionIdsCaptor.capture());
        assertThat(actionIdsCaptor.getValue())
                .containsExactlyInAnyOrderElementsOf(ownedActions.stream().map(Action::getId).toList());
        verify(actionRepository).deleteByOrganizationId(organization.getId());
        verify(organizationRepository).delete(organization);
        verify(refreshTokenService).revokeAllForUser(organizer);
        assertThat(organizer.getRole()).isEqualTo(UserRole.VOLUNTEER);
        assertThat(response.organizationName().el()).isEqualTo("Ελπίδα");
        assertThat(response.organizationName().en()).isEqualTo("Hope");
        assertThat(response.actionsRemoved()).isEqualTo(3);
    }

    @Test
    void demoteWorksIdenticallyForSelfServiceAndAdminInitiated() {
        UUID organizerUserId = UUID.randomUUID();
        UUID adminUserId = UUID.randomUUID();
        Organization organization = new Organization(UUID.randomUUID(), organizerUserId);
        User organizer = new User(organizerUserId, "Org", "Anizer", "org@onehelp.local", "hash");
        organizer.setRole(UserRole.ORGANIZER);

        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId))
                .thenReturn(Optional.of(organization));
        when(userRepository.findById(organizerUserId)).thenReturn(Optional.of(organizer));
        when(actionRepository.findByOrganizationId(organization.getId())).thenReturn(List.of());

        service.demote(organizerUserId, adminUserId);

        assertThat(organizer.getRole()).isEqualTo(UserRole.VOLUNTEER);
        verify(organizationRepository).delete(organization);
    }

    @Test
    void demoteNeverDeletesParticipationsForAnotherOrganizationsActions() {
        UUID organizerUserId = UUID.randomUUID();
        Organization organization = new Organization(UUID.randomUUID(), organizerUserId);
        User organizer = new User(organizerUserId, "Org", "Anizer", "org@onehelp.local", "hash");
        organizer.setRole(UserRole.ORGANIZER);

        UUID ownAction = UUID.randomUUID();
        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId))
                .thenReturn(Optional.of(organization));
        when(userRepository.findById(organizerUserId)).thenReturn(Optional.of(organizer));
        when(actionRepository.findByOrganizationId(organization.getId()))
                .thenReturn(List.of(new Action(ownAction, organization.getId())));

        service.demote(organizerUserId, organizerUserId);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> actionIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(participationRepository).deleteByActionIdIn(actionIdsCaptor.capture());
        // Only this organization's own action id is ever passed — a volunteer's
        // participation in some other organization's action is a disjoint action id,
        // never included here, so it is never at risk of deletion.
        assertThat(actionIdsCaptor.getValue()).containsExactly(ownAction);
    }

    /**
     * The Attendance & QR phase's own cascade step (transactions-and-integrity.md
     * § Organizer demotion cascade) — {@code attendance}/{@code qr_check_in_tokens}
     * rows for the demoted organizer's OWN actions must be deleted, in the same
     * transaction, right after the participation delete.
     */
    @Test
    void demoteCascadesAttendanceAndQrTokenDeletionForOwnedActions() {
        UUID organizerUserId = UUID.randomUUID();
        Organization organization = new Organization(UUID.randomUUID(), organizerUserId);
        User organizer = new User(organizerUserId, "Org", "Anizer", "org@onehelp.local", "hash");
        organizer.setRole(UserRole.ORGANIZER);

        List<Action> ownedActions =
                List.of(new Action(UUID.randomUUID(), organization.getId()), new Action(UUID.randomUUID(), organization.getId()));

        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId))
                .thenReturn(Optional.of(organization));
        when(userRepository.findById(organizerUserId)).thenReturn(Optional.of(organizer));
        when(actionRepository.findByOrganizationId(organization.getId())).thenReturn(ownedActions);

        service.demote(organizerUserId, organizerUserId);

        List<UUID> ownActionIds = ownedActions.stream().map(Action::getId).toList();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> attendanceIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(attendanceRepository).deleteByActionIdIn(attendanceIdsCaptor.capture());
        assertThat(attendanceIdsCaptor.getValue()).containsExactlyInAnyOrderElementsOf(ownActionIds);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> qrTokenIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(qrCheckInTokenRepository).deleteByActionIdIn(qrTokenIdsCaptor.capture());
        assertThat(qrTokenIdsCaptor.getValue()).containsExactlyInAnyOrderElementsOf(ownActionIds);
    }

    /** Mirrors {@link #demoteNeverDeletesParticipationsForAnotherOrganizationsActions()}
     * for attendance/QR — only this organization's own action id is ever passed to
     * either repository, so an attendance/QR row belonging to some other
     * organization's action is never at risk of deletion here. */
    @Test
    void demoteNeverDeletesAttendanceOrQrTokensForAnotherOrganizationsActions() {
        UUID organizerUserId = UUID.randomUUID();
        Organization organization = new Organization(UUID.randomUUID(), organizerUserId);
        User organizer = new User(organizerUserId, "Org", "Anizer", "org@onehelp.local", "hash");
        organizer.setRole(UserRole.ORGANIZER);

        UUID ownAction = UUID.randomUUID();
        when(organizationRepository.findByOrganizerUserIdForUpdate(organizerUserId))
                .thenReturn(Optional.of(organization));
        when(userRepository.findById(organizerUserId)).thenReturn(Optional.of(organizer));
        when(actionRepository.findByOrganizationId(organization.getId()))
                .thenReturn(List.of(new Action(ownAction, organization.getId())));

        service.demote(organizerUserId, organizerUserId);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> attendanceIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(attendanceRepository).deleteByActionIdIn(attendanceIdsCaptor.capture());
        assertThat(attendanceIdsCaptor.getValue()).containsExactly(ownAction);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> qrTokenIdsCaptor = ArgumentCaptor.forClass(List.class);
        verify(qrCheckInTokenRepository).deleteByActionIdIn(qrTokenIdsCaptor.capture());
        assertThat(qrTokenIdsCaptor.getValue()).containsExactly(ownAction);
    }
}
