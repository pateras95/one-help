package com.onehelp.backend.actions.service;

import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.ModerationTransitionRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.common.web.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AdminActionService {

    /** Paginated, optional moderation-status/lifecycle-status filters and free-text search. */
    PageResponse<OrganizerActionResponse> list(
            ActionModerationStatus moderationStatus,
            ActionLifecycleStatus lifecycleStatus,
            String search,
            Pageable pageable);

    /** @throws com.onehelp.backend.actions.exception.ActionNotFoundException if unknown */
    OrganizerActionResponse getById(UUID actionId);

    /** Reuses the same field validation as the organizer's own edit — an admin edit
     * can never produce a record the organizer-facing form would itself reject.
     * Unlike the organizer path, this is never blocked by organization suspension
     * (matches the mock's own admin edit, which never applied the organization gate).
     *
     * @throws com.onehelp.backend.actions.exception.ActionNotFoundException if unknown */
    OrganizerActionResponse updateAdmin(UUID actionId, ActionUpdateRequest request);

    /**
     * @throws com.onehelp.backend.actions.exception.ActionNotFoundException if unknown
     * @throws com.onehelp.backend.actions.exception.ActionModerationNotPendingException
     *     if approving/rejecting a non-PENDING_REVIEW action
     * @throws com.onehelp.backend.actions.exception.ActionInvalidTransitionException if otherwise illegal
     * @throws com.onehelp.backend.actions.exception.ActionRejectionReasonRequiredException
     *     if rejecting without a reason
     */
    OrganizerActionResponse moderate(UUID adminUserId, UUID actionId, ModerationTransitionRequest request);

    /** Delegates into the exact same lifecycle-transition implementation the
     * organizer path uses (transactions-and-integrity.md).
     *
     * @throws com.onehelp.backend.actions.exception.ActionNotFoundException if unknown
     * @throws com.onehelp.backend.actions.exception.ActionInvalidTransitionException if illegal */
    OrganizerActionResponse changeStatus(UUID actionId, ActionTransitionRequest request);
}
