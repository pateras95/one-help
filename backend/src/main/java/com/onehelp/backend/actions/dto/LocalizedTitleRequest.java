package com.onehelp.backend.actions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code actions.title_el}/{@code title_en} — each independently required (ADR-9). */
public record LocalizedTitleRequest(@NotBlank @Size(max = 200) String el, @NotBlank @Size(max = 200) String en) {}
