package com.onehelp.backend.notifications.controller;

import com.onehelp.backend.common.security.CurrentUserProvider;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.notifications.dto.NotificationResponse;
import com.onehelp.backend.notifications.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Notifications", description = "The caller's own in-app notifications")
public class NotificationController {

    private final NotificationService service;
    private final CurrentUserProvider currentUser;

    public NotificationController(NotificationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/me")
    @Operation(summary = "The caller's notifications, newest first")
    public PageResponse<NotificationResponse> mine(
            @PageableDefault(size = 20) @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return service.list(currentUser.currentUserId(), pageable);
    }

    @GetMapping("/me/unread-count")
    @Operation(summary = "Number of unread notifications")
    public Map<String, Long> unreadCount() {
        return Map.of("count", service.unreadCount(currentUser.currentUserId()));
    }

    @PostMapping("/{id}/read")
    @Operation(summary = "Mark one notification as read")
    public Map<String, Boolean> markRead(@PathVariable UUID id) {
        service.markRead(currentUser.currentUserId(), id);
        return Map.of("ok", true);
    }

    @PostMapping("/me/read-all")
    @Operation(summary = "Mark every notification as read")
    public Map<String, Integer> markAllRead() {
        return Map.of("updated", service.markAllRead(currentUser.currentUserId()));
    }
}
