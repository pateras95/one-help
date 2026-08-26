package com.onehelp.backend.actions.controller;

import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.ModerationTransitionRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.service.AdminActionService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrator-only action management and moderation. Class-level
 * {@code @PreAuthorize} mirrors every other admin controller in this codebase — a
 * non-administrator gets {@code common.forbidden} (403) before any method body runs.
 * An administrator never becomes an action's owner — {@code organization_id} is
 * never reassigned by anything here.
 */
@RestController
@RequestMapping("/api/v1/admin/actions")
@PreAuthorize("hasRole('ADMINISTRATOR')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Actions", description = "Administrator-only action management and moderation")
public class AdminActionsController {

    private final AdminActionService adminActionService;
    private final CurrentUserProvider currentUserProvider;

    public AdminActionsController(AdminActionService adminActionService, CurrentUserProvider currentUserProvider) {
        this.adminActionService = adminActionService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @Operation(
            summary = "List actions",
            description = "Paginated, with optional moderation-status/lifecycle-status filters and free-text "
                    + "search (title/location/municipality, both locales). Page size is capped at 100.")
    public PageResponse<OrganizerActionResponse> list(
            @RequestParam(required = false) ActionModerationStatus moderationStatus,
            @RequestParam(required = false) ActionLifecycleStatus lifecycleStatus,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20) @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return adminActionService.list(moderationStatus, lifecycleStatus, search, pageable);
    }

    @GetMapping("/{actionId}")
    @Operation(summary = "Get an action's full administrative detail")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse details(@PathVariable UUID actionId) {
        return adminActionService.getById(actionId);
    }

    @PatchMapping("/{actionId}")
    @Operation(
            summary = "Edit an action's content fields",
            description = "Reuses the exact same field validation as the organizer's own edit. Not blocked by "
                    + "organization suspension (content correction should remain possible regardless).")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse update(@PathVariable UUID actionId, @Valid @RequestBody ActionUpdateRequest request) {
        return adminActionService.updateAdmin(actionId, request);
    }

    @PostMapping("/{actionId}/moderation")
    @Operation(
            summary = "Approve, reject, hide, or restore an action",
            description = "PENDING_REVIEW->APPROVED (approve) or ->REJECTED (reject, reason required). "
                    + "APPROVED->HIDDEN (hide), HIDDEN->APPROVED (restore). REJECTED is terminal.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "400",
                description = "action.moderationNotPending | action.invalidTransition",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "422",
                description = "action.rejectionReasonRequired",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse moderate(
            @PathVariable UUID actionId, @RequestBody ModerationTransitionRequest request) {
        return adminActionService.moderate(currentUserProvider.currentUserId(), actionId, request);
    }

    @PostMapping("/{actionId}/status")
    @Operation(
            summary = "Change an action's lifecycle status (admin-initiated)",
            description = "Delegates to the exact same lifecycle-transition rules the organizer path uses.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "400",
                description = "action.invalidTransition | action.actionDateInPast",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public OrganizerActionResponse changeStatus(
            @PathVariable UUID actionId, @Valid @RequestBody ActionTransitionRequest request) {
        return adminActionService.changeStatus(actionId, request);
    }
}
