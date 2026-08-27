package com.onehelp.backend.attendance.service.impl;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionModeration;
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
import com.onehelp.backend.attendance.exception.AttendanceAlreadyCheckedInException;
import com.onehelp.backend.attendance.exception.AttendanceInvalidTokenException;
import com.onehelp.backend.attendance.exception.AttendanceNotCheckedInException;
import com.onehelp.backend.attendance.exception.AttendanceNotConfirmedException;
import com.onehelp.backend.attendance.exception.AttendanceNotOwnerException;
import com.onehelp.backend.attendance.exception.AttendanceParticipationNotFoundException;
import com.onehelp.backend.attendance.exception.AttendanceQrSessionNotFoundException;
import com.onehelp.backend.attendance.mapper.AttendanceMapper;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.attendance.repository.QrCheckInTokenRepository;
import com.onehelp.backend.attendance.service.AttendanceService;
import com.onehelp.backend.attendance.service.QrTokenService;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.entity.Participation;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transaction boundaries follow transactions-and-integrity.md § QR / manual check-in
 * exactly: the target {@code participations} row is locked ({@code
 * ParticipationRepository.findByIdForUpdate}) for the entire "no existing attendance
 * yet -> insert attendance" sequence, with the database's own {@code UNIQUE
 * (participation_id)} constraint on {@code attendance} as the final, independent
 * backstop (caught via {@link DataIntegrityViolationException} — ADR-15).
 */
@Service
@Transactional
public class AttendanceServiceImpl implements AttendanceService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AttendanceRepository attendanceRepository;
    private final QrCheckInTokenRepository qrCheckInTokenRepository;
    private final ParticipationRepository participationRepository;
    private final ActionRepository actionRepository;
    private final ActionModerationRepository actionModerationRepository;
    private final OrganizationRepository organizationRepository;
    private final ActionMapper actionMapper;
    private final AttendanceMapper attendanceMapper;
    private final QrTokenService qrTokenService;

    public AttendanceServiceImpl(
            AttendanceRepository attendanceRepository,
            QrCheckInTokenRepository qrCheckInTokenRepository,
            ParticipationRepository participationRepository,
            ActionRepository actionRepository,
            ActionModerationRepository actionModerationRepository,
            OrganizationRepository organizationRepository,
            ActionMapper actionMapper,
            AttendanceMapper attendanceMapper,
            QrTokenService qrTokenService) {
        this.attendanceRepository = attendanceRepository;
        this.qrCheckInTokenRepository = qrCheckInTokenRepository;
        this.participationRepository = participationRepository;
        this.actionRepository = actionRepository;
        this.actionModerationRepository = actionModerationRepository;
        this.organizationRepository = organizationRepository;
        this.actionMapper = actionMapper;
        this.attendanceMapper = attendanceMapper;
        this.qrTokenService = qrTokenService;
    }

    @Override
    public AttendanceResponse checkInByQr(UUID userId, String token) {
        QrTokenService.QrTokenClaims claims = qrTokenService.parse(token);

        Action action = actionRepository.findById(claims.actionId()).orElseThrow(AttendanceInvalidTokenException::new);
        QrCheckInToken current = qrCheckInTokenRepository
                .findById(claims.actionId())
                .orElseThrow(AttendanceInvalidTokenException::new);
        // A regenerated token's jti no longer matches — this is what makes
        // regeneration invalidate the previous token even before it expires (ADR-6).
        if (!current.getTokenId().equals(claims.tokenId())) {
            throw new AttendanceInvalidTokenException();
        }
        Organization organization =
                organizationRepository.findById(action.getOrganizationId()).orElseThrow(AttendanceInvalidTokenException::new);
        // A forged organizerId claim is treated identically to any other invalid
        // token (ADR-6) — never a distinguishing error.
        if (!organization.getOrganizerUserId().equals(claims.organizerId())) {
            throw new AttendanceInvalidTokenException();
        }

        ActionModeration moderation = moderationOf(action.getId());
        AttendanceEligibility.requireCheckInEligible(action, moderation, organization);
        AttendanceEligibility.requireWithinCheckInWindow(action, Instant.now());

        Participation participation = participationRepository
                .findByUserIdAndActionIdAndStatus(userId, action.getId(), ParticipationStatus.CONFIRMED)
                .orElseThrow(AttendanceNotConfirmedException::new);
        Participation locked = participationRepository
                .findByIdForUpdate(participation.getId())
                .orElseThrow(AttendanceNotConfirmedException::new);

        Attendance attendance = performCheckIn(locked, action.getId(), userId, CheckInMethod.QR, null);
        return attendanceMapper.toResponse(attendance, false);
    }

    @Override
    public AttendanceResponse checkInManually(UUID organizerId, UUID participationId) {
        Organization organization = requireOwnOrganization(organizerId);

        // Real, ownership-scoped resolution of a bare participation id — replaces the
        // frontend's former getParticipationById stub. The id itself never
        // establishes ownership: it is only ever a lookup key, re-verified against
        // the authenticated organizer's own organization below.
        Participation participation = participationRepository
                .findById(participationId)
                .orElseThrow(AttendanceParticipationNotFoundException::new);
        Action action = actionRepository
                .findById(participation.getActionId())
                .orElseThrow(AttendanceParticipationNotFoundException::new);
        if (!action.getOrganizationId().equals(organization.getId())) {
            throw new AttendanceNotOwnerException();
        }
        if (participation.getStatus() != ParticipationStatus.CONFIRMED) {
            throw new AttendanceNotConfirmedException();
        }

        ActionModeration moderation = moderationOf(action.getId());
        // Manual check-in never enforces the QR check-in window (ADR-11) — organizer
        // discretion is the whole point of this path.
        AttendanceEligibility.requireCheckInEligible(action, moderation, organization);

        Participation locked = participationRepository
                .findByIdForUpdate(participation.getId())
                .orElseThrow(AttendanceParticipationNotFoundException::new);

        Attendance attendance =
                performCheckIn(locked, action.getId(), participation.getUserId(), CheckInMethod.MANUAL, organizerId);
        return attendanceMapper.toResponse(attendance, true);
    }

    private Attendance performCheckIn(
            Participation lockedParticipation, UUID actionId, UUID userId, CheckInMethod method, UUID recordedByOrganizerId) {
        if (attendanceRepository.existsByParticipationId(lockedParticipation.getId())) {
            throw new AttendanceAlreadyCheckedInException();
        }
        Attendance attendance =
                new Attendance(UUID.randomUUID(), lockedParticipation.getId(), actionId, userId, method);
        attendance.setCheckedInAt(Instant.now());
        attendance.setRecordedByOrganizerId(recordedByOrganizerId);
        try {
            return attendanceRepository.save(attendance);
        } catch (DataIntegrityViolationException e) {
            // The unique (participation_id) constraint — the row lock above should
            // already make this unreachable; kept as a defensive fallback (ADR-15).
            throw new AttendanceAlreadyCheckedInException();
        }
    }

    @Override
    public AttendanceResponse checkOut(UUID organizerId, UUID attendanceId) {
        Organization organization = requireOwnOrganization(organizerId);

        Attendance attendance =
                attendanceRepository.findByIdForUpdate(attendanceId).orElseThrow(AttendanceNotCheckedInException::new);
        Action action = actionRepository.findById(attendance.getActionId()).orElseThrow(AttendanceNotCheckedInException::new);
        if (!action.getOrganizationId().equals(organization.getId())) {
            throw new AttendanceNotOwnerException();
        }
        if (attendance.getStatus() != AttendanceStatus.CHECKED_IN) {
            throw new AttendanceNotCheckedInException();
        }

        attendance.setStatus(AttendanceStatus.CHECKED_OUT);
        attendance.setCheckedOutAt(Instant.now());
        return attendanceMapper.toResponse(attendance, true);
    }

    @Override
    public QrSessionResponse generateQrSession(UUID organizerId, UUID actionId) {
        Organization organization = requireOwnOrganization(organizerId);
        Action action = loadOwnedAction(organization.getId(), actionId);
        ActionModeration moderation = moderationOf(action.getId());
        // Generating/regenerating a session is not itself gated by the check-in
        // window (ADR-11 only hard-gates the actual QR check-in call) — an organizer
        // may prepare a code before the window opens.
        AttendanceEligibility.requireCheckInEligible(action, moderation, organization);

        QrTokenService.IssuedQrToken issued = qrTokenService.issue(actionId, organizerId);

        QrCheckInToken current = qrCheckInTokenRepository.findById(actionId).orElseGet(() -> new QrCheckInToken(actionId));
        current.setTokenId(issued.tokenId());
        current.setIssuedAt(issued.issuedAt());
        current.setExpiresAt(issued.expiresAt());
        current.setIssuedByOrganizerId(organizerId);
        qrCheckInTokenRepository.save(current);

        return new QrSessionResponse(issued.token(), issued.expiresAt());
    }

    @Override
    @Transactional(readOnly = true)
    public QrSessionResponse getActiveQrSession(UUID organizerId, UUID actionId) {
        Organization organization = requireOwnOrganization(organizerId);
        loadOwnedAction(organization.getId(), actionId);
        // The signed JWT itself is never persisted (a deliberate security choice —
        // nothing to leak from a database dump), so a previously-issued token can
        // never be reconstructed for a GET after the issuing request's response. The
        // frontend already treats this 404 as "no active session" and falls back to
        // generating a fresh one, which is always safe (ADR-6 — regeneration always
        // supersedes).
        throw new AttendanceQrSessionNotFoundException();
    }

    @Override
    @Transactional(readOnly = true)
    public QrTokenValidationResponse validateToken(String token) {
        QrTokenService.QrTokenClaims claims = qrTokenService.parse(token);

        Action action = actionRepository.findById(claims.actionId()).orElseThrow(AttendanceInvalidTokenException::new);
        QrCheckInToken current = qrCheckInTokenRepository
                .findById(claims.actionId())
                .orElseThrow(AttendanceInvalidTokenException::new);
        if (!current.getTokenId().equals(claims.tokenId())) {
            throw new AttendanceInvalidTokenException();
        }
        Organization organization =
                organizationRepository.findById(action.getOrganizationId()).orElseThrow(AttendanceInvalidTokenException::new);
        if (!organization.getOrganizerUserId().equals(claims.organizerId())) {
            throw new AttendanceInvalidTokenException();
        }

        return new QrTokenValidationResponse(actionMapper.toSummaryFromAction(action));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AttendanceResponse> getActionAttendance(UUID organizerId, UUID actionId, Pageable pageable) {
        Organization organization = requireOwnOrganization(organizerId);
        loadOwnedAction(organization.getId(), actionId);
        Pageable clamped = clamp(pageable);
        return PageResponse.of(
                attendanceRepository.findByActionId(actionId, clamped).map(a -> attendanceMapper.toResponse(a, true)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AttendanceResponse> getUserAttendance(UUID userId, Pageable pageable) {
        Pageable clamped = clamp(pageable);
        return PageResponse.of(
                attendanceRepository.findByUserId(userId, clamped).map(a -> attendanceMapper.toResponse(a, false)));
    }

    private Organization requireOwnOrganization(UUID organizerUserId) {
        return organizationRepository
                .findByOrganizerUserId(organizerUserId)
                .orElseThrow(OrganizerOrganizationMissingException::new);
    }

    /** Direct ids never establish ownership (security-and-authentication.md) — an
     * action that exists but belongs to a different organization is 404, not 403,
     * using attendance's own {@code notOwner} code rather than {@code action.notFound}
     * so every attendance/QR endpoint's error vocabulary stays self-contained. */
    private Action loadOwnedAction(UUID organizationId, UUID actionId) {
        Action action = actionRepository.findById(actionId).orElseThrow(AttendanceNotOwnerException::new);
        if (!action.getOrganizationId().equals(organizationId)) {
            throw new AttendanceNotOwnerException();
        }
        return action;
    }

    private ActionModeration moderationOf(UUID actionId) {
        return actionModerationRepository.findById(actionId).orElseThrow();
    }

    private static Pageable clamp(Pageable pageable) {
        return pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
    }
}
