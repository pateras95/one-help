package com.onehelp.backend.attendance.controller;

import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.dto.QrSessionResponse;
import com.onehelp.backend.attendance.service.AttendanceService;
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
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organizer-only QR session management and attendance visibility for one of the
 * caller's own actions. Class-level {@code @PreAuthorize} mirrors {@code
 * OrganizerParticipantsController} — a non-organizer gets {@code common.forbidden}
 * (403) before any method body runs.
 */
@RestController
@RequestMapping("/api/v1/organizer/actions")
@PreAuthorize("hasRole('ORGANIZER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Organizer Attendance", description = "Organizer-only QR sessions and attendance")
public class OrganizerAttendanceController {

    private final AttendanceService attendanceService;
    private final CurrentUserProvider currentUserProvider;

    public OrganizerAttendanceController(AttendanceService attendanceService, CurrentUserProvider currentUserProvider) {
        this.attendanceService = attendanceService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/{actionId}/qr-token")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Generate (or regenerate, always superseding any previous one) a QR check-in session")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "attendance.notOwner",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "attendance.actionNotJoinable",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public QrSessionResponse generateQrSession(@PathVariable UUID actionId) {
        return attendanceService.generateQrSession(currentUserProvider.currentUserId(), actionId);
    }

    @GetMapping("/{actionId}/qr-token")
    @Operation(summary = "The currently active QR check-in session, if any")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "attendance.notOwner | attendance.qrSessionNotFound",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public QrSessionResponse activeQrSession(@PathVariable UUID actionId) {
        return attendanceService.getActiveQrSession(currentUserProvider.currentUserId(), actionId);
    }

    @GetMapping("/{actionId}/attendance")
    @Operation(summary = "Every attendance record for one of the caller's own actions")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "attendance.notOwner",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public PageResponse<AttendanceResponse> actionAttendance(
            @PathVariable UUID actionId,
            @PageableDefault(size = 50) @SortDefault(sort = "checkedInAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return attendanceService.getActionAttendance(currentUserProvider.currentUserId(), actionId, pageable);
    }
}
