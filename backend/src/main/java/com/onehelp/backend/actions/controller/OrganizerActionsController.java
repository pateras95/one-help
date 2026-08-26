package com.onehelp.backend.actions.controller;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.service.OrganizerActionService;
import com.onehelp.backend.common.security.CurrentUserProvider;
import com.onehelp.backend.common.web.ApiErrorResponse;
import com.onehelp.backend.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organizer-only action management. Class-level {@code @PreAuthorize} — a
 * non-organizer gets {@code common.forbidden} (403) before any method body runs. An
 * organization id is never accepted from the client anywhere here — the caller's own
 * organization is always resolved from the authenticated principal.
 */
@RestController
@RequestMapping("/api/v1/organizer/actions")
@PreAuthorize("hasRole('ORGANIZER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Organizer Actions", description = "Organizer-only action management")
public class OrganizerActionsController {

    private final OrganizerActionService organizerActionService;
    private final CurrentUserProvider currentUserProvider;

    public OrganizerActionsController(
            OrganizerActionService organizerActionService, CurrentUserProvider currentUserProvider) {
        this.organizerActionService = organizerActionService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @Operation(summary = "List the authenticated organizer's own actions")
    public PageResponse<OrganizerActionResponse> list(
            @RequestParam(required = false) ActionLifecycleStatus status,
            @PageableDefault(size = 20) @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return organizerActionService.list(currentUserProvider.currentUserId(), status, pageable);
    }

    @GetMapping("/{actionId}")
    @Operation(summary = "Get one of the authenticated organizer's own actions")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse details(@PathVariable UUID actionId) {
        return organizerActionService.getById(currentUserProvider.currentUserId(), actionId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Create a new action",
            description = "lifecycleStatus must be DRAFT or PUBLISHED. Publishing requires the caller's "
                    + "organization to be APPROVED; any mutation is blocked while it is SUSPENDED.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "403",
                description = "action.organizationSuspended | action.organizationNotApproved",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "422",
                description = "validation.failed | action.invalidCoordinates | action.invalidDateRange",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse create(@Valid @RequestBody ActionCreateRequest request) {
        return organizerActionService.create(currentUserProvider.currentUserId(), request);
    }

    @PatchMapping("/{actionId}")
    @Operation(
            summary = "Edit an action's content fields",
            description = "Status changes are never accepted here — use the dedicated status endpoint.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "action.capacityBelowConfirmed | common.staleWrite",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse update(@PathVariable UUID actionId, @Valid @RequestBody ActionUpdateRequest request) {
        return organizerActionService.update(currentUserProvider.currentUserId(), actionId, request);
    }

    @PostMapping("/{actionId}/status")
    @Operation(
            summary = "Change an action's lifecycle status",
            description = "DRAFT->PUBLISHED/CANCELLED, PUBLISHED->CLOSED/CANCELLED, CLOSED->PUBLISHED (only "
                    + "while startAt is still in the future). CANCELLED is terminal.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "400",
                description = "action.invalidTransition | action.actionDateInPast",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "403",
                description = "action.organizationSuspended | action.organizationNotApproved",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse changeStatus(
            @PathVariable UUID actionId, @Valid @RequestBody ActionTransitionRequest request) {
        return organizerActionService.changeStatus(currentUserProvider.currentUserId(), actionId, request);
    }
}
