package com.onehelp.backend.reports.controller;

import com.onehelp.backend.common.security.CurrentUserProvider;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.reports.dto.CreateReportRequest;
import com.onehelp.backend.reports.dto.ReportResponse;
import com.onehelp.backend.reports.dto.UpdateReportStatusRequest;
import com.onehelp.backend.reports.entity.ReportStatus;
import com.onehelp.backend.reports.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Reports", description = "Problem reports about actions")
public class ReportController {

    private final ReportService service;
    private final CurrentUserProvider currentUser;

    public ReportController(ReportService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping("/actions/{actionId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VOLUNTEER')")
    @Operation(summary = "Report a problem with an action")
    public ReportResponse create(@PathVariable UUID actionId, @Valid @RequestBody CreateReportRequest request) {
        return service.create(currentUser.currentUserId(), actionId, request);
    }

    @GetMapping("/admin/reports")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    @Operation(summary = "All reports, newest first")
    public PageResponse<ReportResponse> list(
            @RequestParam(required = false) ReportStatus status,
            @PageableDefault(size = 50) @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return service.list(status, pageable);
    }

    @PatchMapping("/admin/reports/{reportId}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    @Operation(summary = "Change a report's status")
    public ReportResponse updateStatus(
            @PathVariable UUID reportId, @Valid @RequestBody UpdateReportStatusRequest request) {
        return service.updateStatus(currentUser.currentUserId(), reportId, request);
    }
}
