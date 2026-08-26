package com.onehelp.backend.actions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code actions.location_name_el}/{@code location_name_en}. */
public record LocalizedLocationNameRequest(
        @NotBlank @Size(max = 200) String el, @NotBlank @Size(max = 200) String en) {}
