package com.onehelp.backend.actions.dto;

import com.onehelp.backend.actions.entity.ActionModerationStatus;

/** {@code POST /admin/actions/{id}/moderation}. {@code reason} has no
 * {@code @NotBlank} deliberately — required only when {@code status == REJECTED},
 * checked service-side to raise the specific {@code action.rejectionReasonRequired}
 * code, not the generic {@code validation.failed}. */
public record ModerationTransitionRequest(ActionModerationStatus status, String reason) {}
