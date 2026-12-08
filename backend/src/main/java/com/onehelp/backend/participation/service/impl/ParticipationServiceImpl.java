package com.onehelp.backend.participation.service.impl;

import com.onehelp.backend.notifications.service.NotificationService;
import com.onehelp.backend.users.repository.UserRepository;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.entity.Attendance;
import com.onehelp.backend.attendance.mapper.AttendanceMapper;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.dto.MyActionResponse;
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
import com.onehelp.backend.participation.service.ParticipationService;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Capacity locking (transactions-and-integrity.md § Participation join): {@code join}
 * takes a pessimistic write lock on the {@code actions} row for the entire
 * count-then-insert, serializing every concurrent join attempt for the *same* action
 * (joins on other actions are unaffected). The database's own generated-column unique
 * index ({@code active_confirmation_key}) is a second, independent guard against a
 * duplicate-confirmed row, caught here as a defensive fallback should the lock ever be
 * bypassed.
 */
@Service
@Transactional
public class ParticipationServiceImpl implements ParticipationService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ParticipationRepository participationRepository;
    private final ActionRepository actionRepository;
    private final ActionModerationRepository actionModerationRepository;
    private final OrganizationRepository organizationRepository;
    private final AttendanceRepository attendanceRepository;
    private final ActionMapper actionMapper;
    private final ParticipationMapper participationMapper;
    private final AttendanceMapper attendanceMapper;
    private final UserRepository userRepository;
    private final NotificationService notifications;

    public ParticipationServiceImpl(
            ParticipationRepository participationRepository,
            ActionRepository actionRepository,
            ActionModerationRepository actionModerationRepository,
            OrganizationRepository organizationRepository,
            AttendanceRepository attendanceRepository,
            ActionMapper actionMapper,
            ParticipationMapper participationMapper,
            AttendanceMapper attendanceMapper,
            UserRepository userRepository,
            NotificationService notifications) {
        this.participationRepository = participationRepository;
        this.actionRepository = actionRepository;
        this.actionModerationRepository = actionModerationRepository;
        this.organizationRepository = organizationRepository;
        this.attendanceRepository = attendanceRepository;
        this.actionMapper = actionMapper;
        this.participationMapper = participationMapper;
        this.attendanceMapper = attendanceMapper;
        this.userRepository = userRepository;
        this.notifications = notifications;
    }

    private void notifyOrganizer(String type, UUID organizerUserId, UUID userId, Action action) {
        String volunteer = userRepository.findById(userId)
                .map(u -> (u.getFirstName() + " " + u.getLastName()).trim())
                .orElse("");
        Map<String, Object> params = new HashMap<>();
        params.put("volunteer", volunteer);
        params.put("title", action.getTitleEl() == null ? "" : action.getTitleEl());
        params.put("titleEn", action.getTitleEn() == null ? "" : action.getTitleEn());
        notifications.notify(organizerUserId, type, params, "/organizer/actions/" + action.getId() + "/participants");
    }

    @Override
    public ParticipationResponse join(UUID userId, UUID actionId) {
        Action action = actionRepository.findByIdForUpdate(actionId).orElseThrow(ParticipationActionNotFoundException::new);
        requireJoinable(action);

        ActionModeration moderation = actionModerationRepository.findById(actionId).orElseThrow();
        if (moderation.getStatus() != ActionModerationStatus.APPROVED) {
            throw new ParticipationActionNotModeratedException();
        }

        Organization organization =
                organizationRepository.findById(action.getOrganizationId()).orElseThrow();
        if (organization.getStatus() != OrganizationStatus.APPROVED) {
            throw new ParticipationOrganizationNotApprovedException();
        }

        if (participationRepository.existsByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED)) {
            throw new ParticipationAlreadyJoinedException();
        }

        long confirmedCount = participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED);
        if (confirmedCount >= action.getCapacity()) {
            throw new ParticipationActionFullException();
        }

        Participation participation = new Participation(UUID.randomUUID(), userId, actionId);
        participation.setJoinedAt(Instant.now());
        try {
            participation = participationRepository.save(participation);
        } catch (DataIntegrityViolationException e) {
            // The active_confirmation_key unique index — the row lock above should
            // already make this unreachable; kept as a defensive fallback.
            throw new ParticipationAlreadyJoinedException();
        }
        notifyOrganizer("PARTICIPANT_JOINED", organization.getOrganizerUserId(), userId, action);
        return participationMapper.toResponse(participation);
    }

    /** DRAFT is treated the same as "does not exist" (a volunteer should never learn
     * a draft action exists at all — the same non-disclosure policy ADR-13 already
     * applies to public discovery). CLOSED, CANCELLED, and a past startAt are all
     * "closed" per ADR-10's widened scope. */
    private static void requireJoinable(Action action) {
        if (action.getLifecycleStatus() == ActionLifecycleStatus.DRAFT) {
            throw new ParticipationActionNotFoundException();
        }
        boolean pastDated = !action.getStartAt().isAfter(Instant.now());
        if (action.getLifecycleStatus() == ActionLifecycleStatus.CLOSED
                || action.getLifecycleStatus() == ActionLifecycleStatus.CANCELLED
                || pastDated) {
            throw new ParticipationActionClosedException();
        }
    }

    @Override
    public ParticipationResponse cancel(UUID userId, UUID actionId) {
        Participation participation = participationRepository
                .findForUpdate(userId, actionId, ParticipationStatus.CONFIRMED)
                .orElseThrow(ParticipationNotFoundException::new);
        participation.setStatus(ParticipationStatus.CANCELLED);
        participation.setCancelledAt(Instant.now());
        actionRepository.findById(actionId).ifPresent(action ->
                organizationRepository.findById(action.getOrganizationId()).ifPresent(org ->
                        notifyOrganizer("PARTICIPANT_CANCELLED", org.getOrganizerUserId(), userId, action)));
        return participationMapper.toResponse(participation);
    }

    @Override
    @Transactional(readOnly = true)
    public ParticipationResponse getCurrent(UUID userId, UUID actionId) {
        return participationRepository
                .findByUserIdAndActionIdAndStatus(userId, actionId, ParticipationStatus.CONFIRMED)
                .or(() -> participationRepository.findTopByUserIdAndActionIdAndStatusOrderByCancelledAtDesc(
                        userId, actionId, ParticipationStatus.CANCELLED))
                .map(participationMapper::toResponse)
                .orElseThrow(ParticipationNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MyActionResponse> myActions(UUID userId, ParticipationStatus status, Pageable pageable) {
        Pageable clamped = pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
        Page<Participation> page = participationRepository.findForUser(userId, status, clamped);

        Map<UUID, Action> actionsById = actionRepository
                .findAllById(page.getContent().stream().map(Participation::getActionId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Action::getId, Function.identity()));

        // Batch-fetched, never a per-row query (PART 9 — no N+1 attendance calls).
        Map<UUID, Attendance> attendanceByParticipationId = attendanceRepository
                .findByParticipationIdIn(page.getContent().stream().map(Participation::getId).toList())
                .stream()
                .collect(Collectors.toMap(Attendance::getParticipationId, Function.identity()));

        return PageResponse.of(page.map(participation -> {
            Action action = actionsById.get(participation.getActionId());
            Attendance attendance = attendanceByParticipationId.get(participation.getId());
            AttendanceResponse attendanceResponse = attendance == null ? null : attendanceMapper.toResponse(attendance, false);
            return new MyActionResponse(
                    participationMapper.toResponse(participation),
                    action == null ? null : actionMapper.toSummaryFromAction(action),
                    attendanceResponse);
        }));
    }
}
