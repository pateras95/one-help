package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import jakarta.validation.constraints.NotNull;

/** {@code POST /organizer/actions/{id}/status}, {@code POST /admin/actions/{id}/status}. */
public record ActionTransitionRequest(@NotNull ActionLifecycleStatus status) {}
