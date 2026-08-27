package com.onehelp.backend.attendance.service;

import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.dto.QrSessionResponse;
import com.onehelp.backend.attendance.dto.QrTokenValidationResponse;
import com.onehelp.backend.common.web.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AttendanceService {

    /** VOLUNTEER, self-service QR check-in ({@code POST /attendance/check-in/qr}). */
    AttendanceResponse checkInByQr(UUID userId, String token);

    /** ORGANIZER, one of their own participants ({@code POST
     * /attendance/check-in/manual}) — the real, ownership-scoped replacement for the
     * frontend's former {@code getParticipationById} stub. */
    AttendanceResponse checkInManually(UUID organizerId, UUID participationId);

    /** ORGANIZER, one of their own attendance records ({@code POST
     * /attendance/{id}/check-out}). */
    AttendanceResponse checkOut(UUID organizerId, UUID attendanceId);

    /** ORGANIZER, generates/regenerates the single active QR session for one of
     * their own actions ({@code POST /organizer/actions/{id}/qr-token}) — always
     * supersedes any previous session (ADR-6). */
    QrSessionResponse generateQrSession(UUID organizerId, UUID actionId);

    /** ORGANIZER, the currently active (unexpired) QR session for one of their own
     * actions, if any ({@code GET /organizer/actions/{id}/qr-token}).
     * @throws com.onehelp.backend.attendance.exception.AttendanceQrSessionNotFoundException
     *     if none exists or the existing one has expired */
    QrSessionResponse getActiveQrSession(UUID organizerId, UUID actionId);

    /** Any authenticated role — resolves a scanned/entered token to its action
     * without performing the check-in ({@code POST /attendance/validate-token}). */
    QrTokenValidationResponse validateToken(String token);

    /** ORGANIZER, one of their own actions ({@code GET
     * /organizer/actions/{id}/attendance}). */
    PageResponse<AttendanceResponse> getActionAttendance(UUID organizerId, UUID actionId, Pageable pageable);

    /** Any authenticated role, their own attendance history ({@code GET
     * /attendance/me}). */
    PageResponse<AttendanceResponse> getUserAttendance(UUID userId, Pageable pageable);
}
