package com.onehelp.backend.attendance.controller;

import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.dto.ManualCheckInRequest;
import com.onehelp.backend.attendance.dto.QrCheckInRequest;
import com.onehelp.backend.attendance.dto.QrTokenValidationResponse;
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
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Volunteer self-check-in, organizer manual check-in/check-out, token validation and
 * a caller's own attendance history. A {@code VOLUNTEER}/{@code ORGANIZER}-only
 * {@code @PreAuthorize} guards each role-specific endpoint individually (mixed-role
 * controller, matching {@code ParticipationController}'s pattern) — {@code
 * validate-token} and {@code /me} are open to any authenticated role.
 */
@RestController
@RequestMapping("/api/v1/attendance")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Attendance", description = "Check-in and attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final CurrentUserProvider currentUserProvider;

    public AttendanceController(AttendanceService attendanceService, CurrentUserProvider currentUserProvider) {
        this.attendanceService = attendanceService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/check-in/qr")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VOLUNTEER')")
    @Operation(summary = "Self-service check-in via a scanned/entered organizer QR token")
    @ApiResponses({
        @ApiResponse(
                responseCode = "401",
                description = "attendance.invalidToken | attendance.expiredToken",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "attendance.notConfirmed | attendance.actionNotJoinable | "
                        + "attendance.outsideCheckInWindow | attendance.alreadyCheckedIn",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public AttendanceResponse checkInByQr(@Valid @RequestBody QrCheckInRequest request) {
        return attendanceService.checkInByQr(currentUserProvider.currentUserId(), request.token());
    }

    @PostMapping("/check-in/manual")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Organizer-recorded check-in for one of their own confirmed participants")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "attendance.participationNotFound | attendance.notOwner",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "attendance.notConfirmed | attendance.actionNotJoinable | attendance.alreadyCheckedIn",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public AttendanceResponse checkInManually(@Valid @RequestBody ManualCheckInRequest request) {
        return attendanceService.checkInManually(currentUserProvider.currentUserId(), request.participationId());
    }

    @PostMapping("/{attendanceId}/check-out")
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Check out a currently checked-in attendance record")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "attendance.notOwner",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(
                responseCode = "409",
                description = "attendance.notCheckedIn",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public AttendanceResponse checkOut(@PathVariable UUID attendanceId) {
        return attendanceService.checkOut(currentUserProvider.currentUserId(), attendanceId);
    }

    @PostMapping("/validate-token")
    @Operation(summary = "Resolve a scanned/entered token to its action without checking in")
    @ApiResponses({
        @ApiResponse(
                responseCode = "401",
                description = "attendance.invalidToken | attendance.expiredToken",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public QrTokenValidationResponse validateToken(@Valid @RequestBody QrCheckInRequest request) {
        return attendanceService.validateToken(request.token());
    }

    @GetMapping("/me")
    @Operation(summary = "The caller's own attendance history")
    public PageResponse<AttendanceResponse> myAttendance(
            @PageableDefault(size = 20) @SortDefault(sort = "checkedInAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return attendanceService.getUserAttendance(currentUserProvider.currentUserId(), pageable);
    }
}
