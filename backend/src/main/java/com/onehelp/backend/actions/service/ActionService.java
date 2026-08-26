package com.onehelp.backend.actions.service;

import com.onehelp.backend.actions.dto.ActionDetailsResponse;
import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.common.web.PageResponse;
import java.time.Instant;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Public, unauthenticated action discovery — every read goes through
 * {@code v_public_actions} exclusively (ADR-13). */
public interface ActionService {

    /** Optional {@code category}/{@code search}/{@code dateFrom}/{@code dateTo}
     * filters, always paginated. */
    PageResponse<ActionSummaryResponse> list(
            ActionCategory category, String search, Instant dateFrom, Instant dateTo, Pageable pageable);

    /** @throws com.onehelp.backend.actions.exception.ActionNotFoundException
     *     if the action does not exist or is not publicly visible (never discloses which) */
    ActionDetailsResponse getById(UUID actionId);
}
