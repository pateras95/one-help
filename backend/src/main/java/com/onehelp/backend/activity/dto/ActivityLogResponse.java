package com.onehelp.backend.activity.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ActivityLogResponse(
        UUID id,
        UUID adminUserId,
        String adminName,
        String actionType,
        String targetType,
        UUID targetId,
        Map<String, Object> metadata,
        Instant timestamp) {}
