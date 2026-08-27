package com.onehelp.backend.attendance.dto;

import jakarta.validation.constraints.NotBlank;

/** {@code userId} is deliberately not a field — always the authenticated principal. */
public record QrCheckInRequest(@NotBlank String token) {}
