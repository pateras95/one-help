package com.onehelp.backend.reports.dto;

import com.onehelp.backend.reports.entity.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateReportStatusRequest(@NotNull ReportStatus status, @Size(max = 1000) String note) {}
