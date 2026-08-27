package com.onehelp.backend.attendance.dto;

import java.time.Instant;

/**
 * Sensitivity: owner only (the organizer who generated it). {@code token} is the
 * signed JWT (ADR-6), opaque to the frontend — it is encoded into a QR image
 * client-side and never interpreted there. {@code tokenId}/{@code
 * issuedByOrganizerId} are internal-only fields of {@link
 * com.onehelp.backend.attendance.entity.QrCheckInToken} and are never returned by any
 * API.
 */
public record QrSessionResponse(String token, Instant expiresAt) {}
