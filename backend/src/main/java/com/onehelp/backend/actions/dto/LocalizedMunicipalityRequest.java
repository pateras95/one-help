package com.onehelp.backend.actions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code actions.municipality_el}/{@code municipality_en}. */
public record LocalizedMunicipalityRequest(
        @NotBlank @Size(max = 120) String el, @NotBlank @Size(max = 120) String en) {}
