package com.onehelp.backend.reports.dto;

import com.onehelp.backend.reports.entity.ReportReason;
import com.onehelp.backend.reports.entity.ReportStatus;
import java.time.Instant;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        UUID actionId,
        String actionTitleEl,
        String actionTitleEn,
        UUID reporterUserId,
        String reporterName,
        ReportReason reason,
        String description,
        ReportStatus status,
        UUID resolvedBy,
        Instant resolvedAt,
        String resolutionNote,
        Instant createdAt) {}
