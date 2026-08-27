package com.onehelp.backend.organizations.service.impl;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.attendance.repository.QrCheckInTokenRepository;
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
 * <p>The Participation phase added the participation cascade step: every {@code
 * participations} row belonging to one of THOSE actions is deleted before the
 * actions themselves are — explicit (not left purely to the {@code actions.id ON
 * DELETE CASCADE} FK) so this step is independently verifiable in tests, matching the
 * same "count/delete before the parent goes away" pattern already used for the
 * actions themselves. Critically, this only ever touches participations whose {@code
 * action_id} belongs to THIS organization — a volunteer's own participation history
 * in any OTHER organization's actions is a completely disjoint set of rows and is
 * never touched here, even when the same user is being demoted.
 *
 * <p>The Attendance & QR phase adds the next explicit cascade step, in the same
 * transaction, before the actions themselves are removed: every {@code attendance}
 * row AND every {@code qr_check_in_tokens} row for those SAME action ids is deleted —
 * deliberately BEFORE the participation delete, not after. {@code attendance} rows
 * would also cascade automatically via {@code participation_id ON DELETE CASCADE},
 * but the explicit call is kept for clarity/testability, matching the established
 * pattern — and, critically, to also delete {@code qr_check_in_tokens} rows, which do
 * NOT reference {@code participations} at all (they key off {@code action_id}
 * directly) and would otherwise never be cleaned up by the participation cascade as a
 * side effect. The ordering matters: every {@code deleteByActionIdIn} call here is a
 * Spring Data derived delete (a queued {@code remove()} per matched entity, not a bulk
 * {@code DELETE}), and this whole method flushes as one batch at commit — deleting
 * attendance after participations would let MySQL's own cascade remove those same
 * rows first, leaving Hibernate's still-queued, version-checked attendance delete to
 * match zero rows and fail with a spurious {@code OptimisticLockingFailureException}.
 *
 * <p>{@code action_moderation}/{@code action_moderation_history} rows are cleaned up
 * by the database's own {@code ON DELETE CASCADE} FKs (database-schema.md), not an
 * explicit repository call — there is no business logic in either table that needs to
 * run before deletion. Reports tables do not exist yet (out of scope for this phase)
 * — when that phase lands, its own cascade call must be added here, inside this same
 * transaction, before the actions themselves are deleted.
 */
@Service
public class OrganizerDemotionServiceImpl implements OrganizerDemotionService {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final ActionRepository actionRepository;
    private final ParticipationRepository participationRepository;
    private final AttendanceRepository attendanceRepository;
    private final QrCheckInTokenRepository qrCheckInTokenRepository;
    private final RefreshTokenService refreshTokenService;

    public OrganizerDemotionServiceImpl(
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ActionRepository actionRepository,
            ParticipationRepository participationRepository,
            AttendanceRepository attendanceRepository,
            QrCheckInTokenRepository qrCheckInTokenRepository,
            RefreshTokenService refreshTokenService) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.actionRepository = actionRepository;
        this.participationRepository = participationRepository;
        this.attendanceRepository = attendanceRepository;
        this.qrCheckInTokenRepository = qrCheckInTokenRepository;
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
            // Attendance (and qr_check_in_tokens) BEFORE participations, not after:
            // attendance.participation_id is ON DELETE CASCADE, but Spring Data's
            // derived deleteBy... methods queue a remove() per matched entity rather
            // than issuing a bulk DELETE, and every queued removal in this single
            // @Transactional method is flushed together at commit. If the
            // participations delete were flushed first, MySQL's own cascade would
            // silently remove the same attendance rows as a side effect, and
            // Hibernate's own still-queued, version-checked "delete from attendance"
            // would then match zero rows and fail with a spurious
            // OptimisticLockingFailureException (common.staleWrite) — deleting
            // attendance/qr_check_in_tokens FIRST (while the rows still exist) avoids
            // the race entirely; the participation cascade is then a harmless no-op
            // for rows that are already gone.
            attendanceRepository.deleteByActionIdIn(actionIds);
            qrCheckInTokenRepository.deleteByActionIdIn(actionIds);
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
