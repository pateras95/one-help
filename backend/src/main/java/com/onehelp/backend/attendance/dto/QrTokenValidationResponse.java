package com.onehelp.backend.attendance.dto;

import com.onehelp.backend.actions.dto.ActionSummaryResponse;

/**
 * Response of {@code POST /attendance/validate-token} — resolves a scanned/entered
 * token to its action without performing the check-in itself, so the volunteer's
 * scanner screen can show "you're about to check into X" before they confirm.
 */
public record QrTokenValidationResponse(ActionSummaryResponse action) {}
