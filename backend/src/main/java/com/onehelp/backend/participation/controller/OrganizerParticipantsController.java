package com.onehelp.backend.participation.controller;

import com.onehelp.backend.common.security.CurrentUserProvider;
import com.onehelp.backend.common.web.ApiErrorResponse;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.participation.dto.OrganizerParticipantResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.service.OrganizerParticipantService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organizer-only participant visibility for one of the caller's own actions.
 * Class-level {@code @PreAuthorize} mirrors {@code OrganizerActionsController} — a
 * non-organizer gets {@code common.forbidden} (403) before any method body runs.
 */
@RestController
@RequestMapping("/api/v1/organizer/actions")
@PreAuthorize("hasRole('ORGANIZER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Organizer Participants", description = "Organizer-only participant visibility")
public class OrganizerParticipantsController {

    private final OrganizerParticipantService organizerParticipantService;
    private final CurrentUserProvider currentUserProvider;

    public OrganizerParticipantsController(
            OrganizerParticipantService organizerParticipantService, CurrentUserProvider currentUserProvider) {
        this.organizerParticipantService = organizerParticipantService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/{actionId}/participants")
    @Operation(summary = "List the real participants of one of the caller's own actions")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "action.notFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public PageResponse<OrganizerParticipantResponse> participants(
            @PathVariable UUID actionId,
            @RequestParam(required = false) ParticipationStatus status,
            @PageableDefault(size = 50) @SortDefault(sort = "joinedAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return organizerParticipantService.list(currentUserProvider.currentUserId(), actionId, status, pageable);
    }
}
