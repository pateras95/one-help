package com.onehelp.backend.activity.controller;

import com.onehelp.backend.activity.dto.ActivityLogResponse;
import com.onehelp.backend.activity.service.ActivityLogService;
import com.onehelp.backend.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/activity")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMINISTRATOR')")
@Tag(name = "Admin activity", description = "Administrator activity log")
public class AdminActivityController {

    private final ActivityLogService service;

    public AdminActivityController(ActivityLogService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Administrator activity log, newest first")
    public PageResponse<ActivityLogResponse> list(
            @PageableDefault(size = 20) @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return service.list(pageable);
    }
}
