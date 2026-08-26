package com.onehelp.backend.actions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code actions.description_el}/{@code description_en} — each independently
 * required (ADR-9). No fixed minimum (unlike organizations' supporting text) since
 * the frontend form never imposed one; capped defensively at a practical maximum. */
public record LocalizedActionDescriptionRequest(
        @NotBlank @Size(max = 5000) String el, @NotBlank @Size(max = 5000) String en) {}
