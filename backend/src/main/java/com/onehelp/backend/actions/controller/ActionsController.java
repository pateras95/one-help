package com.onehelp.backend.actions.controller;

import com.onehelp.backend.actions.dto.ActionDetailsResponse;
import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.service.ActionService;
import com.onehelp.backend.common.web.ApiErrorResponse;
import com.onehelp.backend.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public, unauthenticated action discovery. Every read here queries
 * {@code v_public_actions} exclusively (ADR-13) — a draft/cancelled action, one still
 * pending moderation, or one belonging to a non-approved organization can never
 * appear, and a direct-by-id request for one returns 404, never 403 (avoids
 * confirming the id exists at all to an unauthorized caller).
 */
@RestController
@RequestMapping("/api/v1/actions")
@Tag(name = "Actions", description = "Public action discovery")
public class ActionsController {

    private final ActionService actionService;

    public ActionsController(ActionService actionService) {
        this.actionService = actionService;
    }

    @GetMapping
    @Operation(
            summary = "List publicly visible actions",
            description = "Optional category/search/date-range filters. `datePreset` (today|week|month) is a "
                    + "convenience alternative to explicit dateFrom/dateTo, computed from the server's current "
                    + "UTC time. Page size is capped at 100.")
    public PageResponse<ActionSummaryResponse> list(
            @RequestParam(required = false) ActionCategory category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String datePreset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant dateTo,
            @PageableDefault(size = 20) @SortDefault(sort = "startAt", direction = Sort.Direction.ASC)
                    Pageable pageable) {
        Instant resolvedFrom = dateFrom;
        Instant resolvedTo = dateTo;
        if (datePreset != null && !datePreset.isBlank() && !"all".equalsIgnoreCase(datePreset)) {
            Instant now = Instant.now();
            resolvedFrom = now;
            resolvedTo =
                    switch (datePreset.toLowerCase()) {
                        case "today" -> now.plus(1, ChronoUnit.DAYS);
                        case "week" -> now.plus(7, ChronoUnit.DAYS);
                        case "month" -> now.plus(30, ChronoUnit.DAYS);
                        default -> dateTo;
                    };
        }
        return actionService.list(category, search, resolvedFrom, resolvedTo, pageable);
    }

    @GetMapping("/{actionId}")
    @Operation(summary = "Get a publicly visible action's full detail")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                content = @Content(schema = @Schema(implementation = ActionDetailsResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ActionDetailsResponse details(@PathVariable UUID actionId) {
        return actionService.getById(actionId);
    }
}
