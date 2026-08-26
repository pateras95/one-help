package com.onehelp.backend.participation.service;

import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.participation.dto.MyActionResponse;
import com.onehelp.backend.participation.dto.ParticipationResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Volunteer-facing participation management. Every method resolves the caller's own
 * user id from the authenticated principal ({@code CurrentUserProvider}) — no method
 * accepts a client-supplied {@code userId} (security-and-authentication.md).
 */
public interface ParticipationService {

    /**
     * @throws com.onehelp.backend.participation.exception.ParticipationActionNotFoundException
     *     if the action does not exist, or is a DRAFT a volunteer should not know about
     * @throws com.onehelp.backend.participation.exception.ParticipationActionClosedException
     *     if CLOSED/CANCELLED, or its startAt has already passed
     * @throws com.onehelp.backend.participation.exception.ParticipationActionNotModeratedException
     *     if moderation is not APPROVED
     * @throws com.onehelp.backend.participation.exception.ParticipationOrganizationNotApprovedException
     *     if the owning organization is not APPROVED
     * @throws com.onehelp.backend.participation.exception.ParticipationAlreadyJoinedException
     *     if the caller already has a CONFIRMED participation for this action
     * @throws com.onehelp.backend.participation.exception.ParticipationActionFullException
     *     if capacity has already been reached
     */
    ParticipationResponse join(UUID userId, UUID actionId);

    /**
     * @throws com.onehelp.backend.participation.exception.ParticipationNotFoundException
     *     if the caller has no currently-confirmed participation for this action
     */
    ParticipationResponse cancel(UUID userId, UUID actionId);

    /**
     * The caller's "current" participation for this action: the confirmed record if
     * one exists, otherwise the most recently cancelled one.
     *
     * @throws com.onehelp.backend.participation.exception.ParticipationNotFoundException
     *     if no participation of any status exists
     */
    ParticipationResponse getCurrent(UUID userId, UUID actionId);

    /** {@code GET /participations/me} — every participation the caller has ever had,
     * each with its Action's real summary embedded (never a separate per-row fetch). */
    PageResponse<MyActionResponse> myActions(UUID userId, ParticipationStatus status, Pageable pageable);
}
