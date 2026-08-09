package com.onehelp.backend.organizations.service.impl;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.auth.service.RefreshTokenService;
import com.onehelp.backend.organizations.dto.LocalizedText;
import com.onehelp.backend.organizations.dto.OrganizerDemotionResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.organizations.service.OrganizerDemotionService;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import com.onehelp.backend.users.entity.User;
import com.onehelp.backend.users.entity.UserRole;
import com.onehelp.backend.users.exception.UserNotFoundException;
import com.onehelp.backend.users.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single transactional demotion cascade (transactions-and-integrity.md
 * § Organizer demotion cascade). Every action owned by the organization is counted
 * (for {@code actionsRemoved}) and deleted before the organization row itself is
 * deleted — the count must happen first, since the rows are gone afterward.
 *
 * <p>The Participation phase adds the one remaining explicit cascade step: every
 * {@code participations} row belonging to one of THOSE actions is deleted before the
 * actions themselves are — explicit (not left purely to the {@code actions.id ON
 * DELETE CASCADE} FK) so this step is independently verifiable in tests, matching the
 * same "count/delete before the parent goes away" pattern already used for the
 * actions themselves. Critically, this only ever touches participations whose {@code
 * action_id} belongs to THIS organization — a volunteer's own participation history
 * in any OTHER organization's actions is a completely disjoint set of rows and is
 * never touched here, even when the same user is being demoted.
 *
 * <p>{@code action_moderation}/{@code action_moderation_history} rows are cleaned up
 * by the database's own {@code ON DELETE CASCADE} FKs (database-schema.md), not an
 * explicit repository call — there is no business logic in either table that needs to
 * run before deletion. Attendance/QR/Reports tables do not exist yet (out of scope for
 * this phase) — when that phase lands, its own cascade call must be added here, inside
 * this same transaction, before the actions themselves are deleted.
 */
@Service
public class OrganizerDemotionServiceImpl implements OrganizerDemotionService {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final ActionRepository actionRepository;
    private final ParticipationRepository participationRepository;
    private final RefreshTokenService refreshTokenService;

    public OrganizerDemotionServiceImpl(
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ActionRepository actionRepository,
            ParticipationRepository participationRepository,
            RefreshTokenService refreshTokenService) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.actionRepository = actionRepository;
        this.participationRepository = participationRepository;
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    @Transactional
    public OrganizerDemotionResponse demote(UUID organizerUserId, UUID initiatedBy) {
        Organization organization = organizationRepository
                .findByOrganizerUserIdForUpdate(organizerUserId)
                .orElseThrow(OrganizerOrganizationMissingException::new);
        User organizer = userRepository.findById(organizerUserId).orElseThrow(UserNotFoundException::new);

        LocalizedText organizationName = new LocalizedText(organization.getNameEl(), organization.getNameEn());

        List<UUID> actionIds = actionRepository.findByOrganizationId(organization.getId()).stream()
                .map(Action::getId)
                .toList();
        if (!actionIds.isEmpty()) {
            participationRepository.deleteByActionIdIn(actionIds);
        }

        long actionsRemoved = actionRepository.countByOrganizationId(organization.getId());
        actionRepository.deleteByOrganizationId(organization.getId());

        organizationRepository.delete(organization);
        organizer.setRole(UserRole.VOLUNTEER);
        refreshTokenService.revokeAllForUser(organizer);

        return new OrganizerDemotionResponse(organizationName, Math.toIntExact(actionsRemoved));
    }
}
