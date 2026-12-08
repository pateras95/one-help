package com.onehelp.backend.reports.dto;

import com.onehelp.backend.reports.entity.ReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateReportRequest(@NotNull ReportReason reason, @Size(max = 2000) String description) {}
