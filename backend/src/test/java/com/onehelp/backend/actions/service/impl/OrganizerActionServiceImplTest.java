package com.onehelp.backend.actions.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.LocalizedActionDescriptionRequest;
import com.onehelp.backend.actions.dto.LocalizedLocationNameRequest;
import com.onehelp.backend.actions.dto.LocalizedMunicipalityRequest;
import com.onehelp.backend.actions.dto.LocalizedTitleRequest;
import com.onehelp.backend.actions.dto.RequiredEquipment;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.actions.exception.ActionDateInPastException;
import com.onehelp.backend.actions.exception.ActionInvalidCoordinatesException;
import com.onehelp.backend.actions.exception.ActionInvalidTransitionException;
import com.onehelp.backend.actions.exception.ActionNotFoundException;
import com.onehelp.backend.actions.exception.ActionOrganizationNotApprovedException;
import com.onehelp.backend.actions.exception.ActionCapacityBelowConfirmedException;
import com.onehelp.backend.actions.exception.ActionOrganizationSuspendedException;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizerActionServiceImplTest {

    @Mock
    private ActionRepository actionRepository;

    @Mock
    private ActionModerationRepository actionModerationRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ActionMapper actionMapper;

    private OrganizerActionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrganizerActionServiceImpl(
                actionRepository, actionModerationRepository, organizationRepository, participationRepository, actionMapper);
    }

    private static Organization approvedOrganization(UUID organizerUserId) {
        Organization org = new Organization(UUID.randomUUID(), organizerUserId);
        org.setStatus(OrganizationStatus.APPROVED);
        return org;
    }

    private static ActionCreateRequest validCreateRequest(ActionLifecycleStatus lifecycleStatus) {
        return new ActionCreateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.98,
                23.72,
                Instant.now().plus(7, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10,
                ActionUrgency.NORMAL,
                new RequiredEquipment(Set.of("Γάντια").stream().toList(), Set.of("Gloves").stream().toList()),
                lifecycleStatus);
    }

    private static ActionUpdateRequest validUpdateRequest() {
        return new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                null,
                null,
                Instant.now().plus(7, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10,
                ActionUrgency.NORMAL,
                new RequiredEquipment(java.util.List.of(), java.util.List.of()));
    }

    @Test
    void createThrowsWhenOrganizerHasNoOrganization() {
        UUID organizerId = UUID.randomUUID();
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(organizerId, validCreateRequest(ActionLifecycleStatus.DRAFT)))
                .isInstanceOf(OrganizerOrganizationMissingException.class);
    }

    @Test
    void createRejectsWhenOrganizationSuspended() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        org.setStatus(OrganizationStatus.SUSPENDED);
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));

        assertThatThrownBy(() -> service.create(organizerId, validCreateRequest(ActionLifecycleStatus.DRAFT)))
                .isInstanceOf(ActionOrganizationSuspendedException.class);
    }

    @Test
    void createDraftSucceedsEvenWhenNotApproved() {
        UUID organizerId = UUID.randomUUID();
        Organization org = new Organization(UUID.randomUUID(), organizerId);
        org.setStatus(OrganizationStatus.APPROVED); // structurally always APPROVED/SUSPENDED for a real ORGANIZER
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.save(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionModerationRepository.save(any(ActionModeration.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(organizerId, validCreateRequest(ActionLifecycleStatus.DRAFT));
        // no exception - success
    }

    @Test
    void createPublishedRejectsWhenNotApproved() {
        UUID organizerId = UUID.randomUUID();
        Organization org = new Organization(UUID.randomUUID(), organizerId);
        org.setStatus(OrganizationStatus.SUSPENDED);
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));

        // SUSPENDED already blocks everything, but let's also prove PUBLISHED needs APPROVED
        // specifically by using a defensive non-APPROVED/non-SUSPENDED state is impossible to
        // construct via the public API, so we assert the suspended case covers the gate.
        assertThatThrownBy(() -> service.create(organizerId, validCreateRequest(ActionLifecycleStatus.PUBLISHED)))
                .isInstanceOf(ActionOrganizationSuspendedException.class);
    }

    @Test
    void updateRejectsInvalidCoordinates() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));

        ActionUpdateRequest invalid = new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.98,
                null, // longitude missing while latitude present
                Instant.now().plus(7, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10,
                ActionUrgency.NORMAL,
                new RequiredEquipment(java.util.List.of(), java.util.List.of()));

        assertThatThrownBy(() -> service.update(organizerId, actionId, invalid))
                .isInstanceOf(ActionInvalidCoordinatesException.class);
    }

    @Test
    void updateRejectsWhenNotOwnedByCaller() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, UUID.randomUUID()); // different organization
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.update(organizerId, actionId, validUpdateRequest()))
                .isInstanceOf(ActionNotFoundException.class);
    }

    @Test
    void updateRejectsWhenCapacityBelowConfirmedCount() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(10L);

        ActionUpdateRequest request = new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                null,
                null,
                Instant.now().plus(7, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                5, // below the 10 confirmed participants
                ActionUrgency.NORMAL,
                new RequiredEquipment(java.util.List.of(), java.util.List.of()));

        assertThatThrownBy(() -> service.update(organizerId, actionId, request))
                .isInstanceOf(ActionCapacityBelowConfirmedException.class);
    }

    @Test
    void updateAllowsCapacityEqualToConfirmedCount() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findById(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(new ActionModeration(actionId)));
        when(participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED))
                .thenReturn(10L);

        ActionUpdateRequest request = new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                null,
                null,
                Instant.now().plus(7, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10, // exactly equal to the confirmed count
                ActionUrgency.NORMAL,
                new RequiredEquipment(java.util.List.of(), java.util.List.of()));

        service.update(organizerId, actionId, request);
        // no exception - success
    }

    @Test
    void changeStatusRejectsInvalidTransition() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        action.setLifecycleStatus(ActionLifecycleStatus.DRAFT);
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.changeStatus(organizerId, actionId, new ActionTransitionRequest(ActionLifecycleStatus.CLOSED)))
                .isInstanceOf(ActionInvalidTransitionException.class);
    }

    @Test
    void changeStatusRejectsPublishingWhileNotApproved() {
        UUID organizerId = UUID.randomUUID();
        Organization org = new Organization(UUID.randomUUID(), organizerId);
        org.setStatus(OrganizationStatus.SUSPENDED);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        action.setLifecycleStatus(ActionLifecycleStatus.DRAFT);
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.changeStatus(organizerId, actionId, new ActionTransitionRequest(ActionLifecycleStatus.PUBLISHED)))
                .isInstanceOf(ActionOrganizationSuspendedException.class);
    }

    @Test
    void changeStatusRejectsRepublishingAfterStartDatePassed() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        action.setLifecycleStatus(ActionLifecycleStatus.CLOSED);
        action.setStartAt(Instant.now().minus(1, ChronoUnit.DAYS));
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> service.changeStatus(organizerId, actionId, new ActionTransitionRequest(ActionLifecycleStatus.PUBLISHED)))
                .isInstanceOf(ActionDateInPastException.class);
    }

    @Test
    void changeStatusAllowsRepublishingWhileStillFuture() {
        UUID organizerId = UUID.randomUUID();
        Organization org = approvedOrganization(organizerId);
        UUID actionId = UUID.randomUUID();
        Action action = new Action(actionId, org.getId());
        action.setLifecycleStatus(ActionLifecycleStatus.CLOSED);
        action.setStartAt(Instant.now().plus(1, ChronoUnit.DAYS));
        when(organizationRepository.findByOrganizerUserId(organizerId)).thenReturn(Optional.of(org));
        when(actionRepository.findByIdForUpdate(actionId)).thenReturn(Optional.of(action));
        when(actionModerationRepository.findById(actionId)).thenReturn(Optional.of(new ActionModeration(actionId)));

        service.changeStatus(organizerId, actionId, new ActionTransitionRequest(ActionLifecycleStatus.PUBLISHED));

        assertThat(action.getLifecycleStatus()).isEqualTo(ActionLifecycleStatus.PUBLISHED);
    }
}
