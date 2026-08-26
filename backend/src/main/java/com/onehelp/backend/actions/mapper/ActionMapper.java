package com.onehelp.backend.actions.mapper;

import com.onehelp.backend.actions.dto.ActionDetailsResponse;
import com.onehelp.backend.actions.dto.ActionDisplayStatus;
import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.dto.OrganizationPublicSummary;
import com.onehelp.backend.actions.dto.OrganizationSummaryRef;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.dto.RequiredEquipment;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.PublicActionView;
import com.onehelp.backend.organizations.dto.LocalizedText;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import com.onehelp.backend.users.dto.UserSummaryResponse;
import com.onehelp.backend.users.mapper.UserMapper;
import com.onehelp.backend.users.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Hand-written (not MapStruct) — {@code organizationSummary}/{@code
 * organizationDetails} require an {@link OrganizationRepository} lookup, not a plain
 * field copy, and {@code status}/{@code registeredCount} are computed, not persisted
 * (ADR-5: always a live {@code COUNT(*)} over confirmed {@code participations}, never
 * a denormalized counter). Mirrors {@code OrganizationMapper}'s established pattern
 * exactly.
 */
@Component
public class ActionMapper {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ParticipationRepository participationRepository;

    public ActionMapper(
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            UserMapper userMapper,
            ParticipationRepository participationRepository) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.participationRepository = participationRepository;
    }

    /** Public list row. */
    public ActionSummaryResponse toSummary(PublicActionView view) {
        int registeredCount = confirmedCount(view.getId());
        return new ActionSummaryResponse(
                view.getId(),
                view.getCategory(),
                new LocalizedText(view.getTitleEl(), view.getTitleEn()),
                new LocalizedText(view.getDescriptionEl(), view.getDescriptionEn()),
                new LocalizedText(view.getLocationNameEl(), view.getLocationNameEn()),
                new LocalizedText(view.getMunicipalityEl(), view.getMunicipalityEn()),
                view.getLatitude(),
                view.getLongitude(),
                view.getStartAt(),
                view.getEndAt(),
                view.getTimezone(),
                view.getCapacity(),
                registeredCount,
                view.getUrgency(),
                computeDisplayStatus(view.getLifecycleStatus(), view.getStartAt(), view.getCapacity(), registeredCount),
                buildOrganizationSummaryRef(view.getOrganizationId()));
    }

    /** Public detail — {@code moderationStatus}/{@code moderationReason} are always
     * {@code null} here (public-safe only); the owning organizer/admin see those via
     * their own dedicated {@code OrganizerActionResponse} endpoints instead. */
    public ActionDetailsResponse toDetails(PublicActionView view) {
        int registeredCount = confirmedCount(view.getId());
        return new ActionDetailsResponse(
                view.getId(),
                view.getCategory(),
                new LocalizedText(view.getTitleEl(), view.getTitleEn()),
                new LocalizedText(view.getDescriptionEl(), view.getDescriptionEn()),
                new LocalizedText(view.getLocationNameEl(), view.getLocationNameEn()),
                new LocalizedText(view.getMunicipalityEl(), view.getMunicipalityEn()),
                view.getLatitude(),
                view.getLongitude(),
                view.getStartAt(),
                view.getEndAt(),
                view.getTimezone(),
                view.getCapacity(),
                registeredCount,
                view.getUrgency(),
                new RequiredEquipment(view.getRequiredEquipmentEl(), view.getRequiredEquipmentEn()),
                computeDisplayStatus(view.getLifecycleStatus(), view.getStartAt(), view.getCapacity(), registeredCount),
                buildOrganizationPublicSummary(view.getOrganizationId()),
                null,
                null);
    }

    /** The owner's (organizer or admin) own perspective — full moderation detail,
     * real {@code lifecycleStatus}, optimistic-lock metadata. */
    public OrganizerActionResponse toOrganizerResponse(Action action, ActionModeration moderation) {
        int registeredCount = confirmedCount(action.getId());
        Organization organization = organizationRepository.findById(action.getOrganizationId()).orElseThrow();
        UserSummaryResponse organizer =
                userRepository.findById(organization.getOrganizerUserId()).map(userMapper::toSummary).orElse(null);
        return new OrganizerActionResponse(
                action.getId(),
                action.getCategory(),
                new LocalizedText(action.getTitleEl(), action.getTitleEn()),
                new LocalizedText(action.getDescriptionEl(), action.getDescriptionEn()),
                new LocalizedText(action.getLocationNameEl(), action.getLocationNameEn()),
                new LocalizedText(action.getMunicipalityEl(), action.getMunicipalityEn()),
                action.getLatitude(),
                action.getLongitude(),
                action.getStartAt(),
                action.getEndAt(),
                action.getTimezone(),
                action.getCapacity(),
                registeredCount,
                action.getUrgency(),
                new RequiredEquipment(action.getRequiredEquipmentEl(), action.getRequiredEquipmentEn()),
                action.getLifecycleStatus(),
                moderation.getStatus(),
                moderation.getReason(),
                moderation.getReviewedAt(),
                action.getCreatedAt(),
                action.getUpdatedAt(),
                action.getVersion(),
                buildOrganizationSummaryRef(organization),
                organizer);
    }

    /**
     * A {@code CONFIRMED}-participation summary for one of the caller's own actions,
     * used by "My Actions" ({@code GET /participations/me}) — built directly from the
     * raw {@link Action} entity rather than {@link PublicActionView}, since a
     * volunteer's own participation history must remain visible even after the action
     * is later closed/cancelled/hidden (it would otherwise vanish from {@code
     * v_public_actions}).
     */
    public ActionSummaryResponse toSummaryFromAction(Action action) {
        int registeredCount = confirmedCount(action.getId());
        return new ActionSummaryResponse(
                action.getId(),
                action.getCategory(),
                new LocalizedText(action.getTitleEl(), action.getTitleEn()),
                new LocalizedText(action.getDescriptionEl(), action.getDescriptionEn()),
                new LocalizedText(action.getLocationNameEl(), action.getLocationNameEn()),
                new LocalizedText(action.getMunicipalityEl(), action.getMunicipalityEn()),
                action.getLatitude(),
                action.getLongitude(),
                action.getStartAt(),
                action.getEndAt(),
                action.getTimezone(),
                action.getCapacity(),
                registeredCount,
                action.getUrgency(),
                computeDisplayStatus(action.getLifecycleStatus(), action.getStartAt(), action.getCapacity(), registeredCount),
                buildOrganizationSummaryRef(action.getOrganizationId()));
    }

    private int confirmedCount(UUID actionId) {
        return (int) participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED);
    }

    /**
     * Matches the mock's own {@code computeStatus} exactly: {@code CLOSED} (or, since
     * the Participation phase, {@code CANCELLED} — see {@link #toSummaryFromAction})
     * lifecycle wins outright; otherwise a past {@code startAt} means {@code
     * COMPLETED}; then at/over capacity means {@code FULL}; otherwise {@code OPEN}.
     * {@code DRAFT} actions never reach this method via {@link PublicActionView}
     * (excluded from {@code v_public_actions} entirely, ADR-13) and cannot have a
     * participation either (a volunteer can never join a draft), so it is unreachable
     * via {@link #toSummaryFromAction} too.
     */
    private static ActionDisplayStatus computeDisplayStatus(
            ActionLifecycleStatus lifecycleStatus, Instant startAt, int capacity, int registeredCount) {
        if (lifecycleStatus == ActionLifecycleStatus.CLOSED || lifecycleStatus == ActionLifecycleStatus.CANCELLED) {
            return ActionDisplayStatus.CLOSED;
        }
        if (startAt.isBefore(Instant.now())) {
            return ActionDisplayStatus.COMPLETED;
        }
        if (registeredCount >= capacity) {
            return ActionDisplayStatus.FULL;
        }
        return ActionDisplayStatus.OPEN;
    }

    private OrganizationSummaryRef buildOrganizationSummaryRef(UUID organizationId) {
        return buildOrganizationSummaryRef(organizationRepository.findById(organizationId).orElseThrow());
    }

    private OrganizationSummaryRef buildOrganizationSummaryRef(Organization organization) {
        return new OrganizationSummaryRef(
                organization.getId(),
                new LocalizedText(organization.getNameEl(), organization.getNameEn()),
                organization.getOrganizationType());
    }

    private OrganizationPublicSummary buildOrganizationPublicSummary(UUID organizationId) {
        Organization organization = organizationRepository.findById(organizationId).orElseThrow();
        return new OrganizationPublicSummary(
                organization.getId(),
                new LocalizedText(organization.getNameEl(), organization.getNameEn()),
                new LocalizedText(organization.getDescriptionEl(), organization.getDescriptionEn()),
                organization.getOrganizationType(),
                organization.getContactEmail(),
                organization.getPhone(),
                organization.getWebsite(),
                organization.getMunicipality(),
                organization.getCategories());
    }
}
