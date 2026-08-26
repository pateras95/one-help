package com.onehelp.backend.participation.controller;

import com.onehelp.backend.common.security.CurrentUserProvider;
import com.onehelp.backend.common.web.ApiErrorResponse;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.participation.dto.MyActionResponse;
import com.onehelp.backend.participation.dto.ParticipationResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.service.ParticipationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Volunteer participation: join/cancel/current-status and "My Actions". A
 * {@code VOLUNTEER}-only {@code @PreAuthorize} guards every mutating/self-lookup
 * endpoint here — an {@code ORGANIZER}/{@code ADMINISTRATOR} caller gets
 * {@code common.forbidden} (403) before the method body runs, closing the gap
 * flagged in risks-and-open-decisions.md item 1 (the mock never enforced this at
 * all). {@code GET /participations/me} is open to any authenticated role (it simply
 * returns an empty page for a caller who has never joined anything).
 *
 * <p>These paths are NOT covered by {@code SecurityConfig}'s public-actions
 * allowance — that allowance was narrowed from {@code /api/v1/actions/**} to
 * {@code /api/v1/actions/*} specifically so join/cancel/participation-status here
 * always require authentication (see {@code SecurityConfig} for the fix).
 */
@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Participation", description = "Volunteer participation in actions")
public class ParticipationController {

    private final ParticipationService participationService;
    private final CurrentUserProvider currentUserProvider;

    public ParticipationController(ParticipationService participationService, CurrentUserProvider currentUserProvider) {
        this.participationService = participationService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/actions/{actionId}/participate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VOLUNTEER')")
    @Operation(summary = "Join an action")
    @ApiResponses({
        @ApiResponse(
                responseCode = "403",
                description = "participation.actionNotModerated | participation.organizationNotApproved",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "participation.actionNotFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "participation.actionClosed | participation.actionFull | participation.alreadyJoined",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ParticipationResponse participate(@PathVariable UUID actionId) {
        return participationService.join(currentUserProvider.currentUserId(), actionId);
    }

    @DeleteMapping("/actions/{actionId}/participate")
    @PreAuthorize("hasRole('VOLUNTEER')")
    @Operation(
            summary = "Cancel participation in an action",
            description = "A soft-cancel (status -> CANCELLED, cancelledAt stamped) — never a hard delete.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "participation.participationNotFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ParticipationResponse cancelParticipation(@PathVariable UUID actionId) {
        return participationService.cancel(currentUserProvider.currentUserId(), actionId);
    }

    @GetMapping("/actions/{actionId}/participation")
    @PreAuthorize("hasRole('VOLUNTEER')")
    @Operation(summary = "Get the caller's own participation status for an action")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "participation.participationNotFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ParticipationResponse participation(@PathVariable UUID actionId) {
        return participationService.getCurrent(currentUserProvider.currentUserId(), actionId);
    }

    @GetMapping("/participations/me")
    @Operation(summary = "The caller's own participation history, each with its Action's summary embedded")
    public PageResponse<MyActionResponse> myActions(
            @RequestParam(required = false) ParticipationStatus status,
            @PageableDefault(size = 20) @SortDefault(sort = "joinedAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return participationService.myActions(currentUserProvider.currentUserId(), status, pageable);
    }
}
