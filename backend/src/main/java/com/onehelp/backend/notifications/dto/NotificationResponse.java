package com.onehelp.backend.notifications.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NotificationResponse(
        UUID id, String type, Map<String, Object> params, String link, Instant readAt, Instant createdAt) {}
