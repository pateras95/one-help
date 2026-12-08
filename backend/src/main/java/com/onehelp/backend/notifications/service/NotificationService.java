package com.onehelp.backend.notifications.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.notifications.dto.NotificationResponse;
import com.onehelp.backend.notifications.entity.Notification;
import com.onehelp.backend.notifications.repository.NotificationRepository;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * In-app notifications. {@link #notify} is called from other domains' services
 * inside their own transaction, so a notification is only ever persisted if the
 * event that caused it commits.
 */
@Service
@Transactional
public class NotificationService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final NotificationRepository repository;
    private final ObjectMapper objectMapper;

    public NotificationService(NotificationRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void notify(UUID userId, String type, Map<String, Object> params, String link) {
        String json = null;
        try {
            json = params == null || params.isEmpty() ? null : objectMapper.writeValueAsString(params);
        } catch (JsonProcessingException ignored) {
            // A notification without its parameters is still better than failing the business action.
        }
        repository.save(new Notification(userId, type, json, link));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID userId, Pageable pageable) {
        return PageResponse.of(repository.findByUserIdOrderByCreatedAtDesc(userId, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    public void markRead(UUID userId, UUID notificationId) {
        repository.findById(notificationId).filter(n -> n.getUserId().equals(userId)).ifPresent(n -> {
            if (n.getReadAt() == null) {
                n.setReadAt(Instant.now());
            }
        });
    }

    public int markAllRead(UUID userId) {
        return repository.markAllRead(userId, Instant.now());
    }

    private NotificationResponse toResponse(Notification n) {
        Map<String, Object> params = Collections.emptyMap();
        if (n.getParamsJson() != null) {
            try {
                params = objectMapper.readValue(n.getParamsJson(), MAP_TYPE);
            } catch (JsonProcessingException ignored) {
                // leave empty
            }
        }
        return new NotificationResponse(n.getId(), n.getType(), params, n.getLink(), n.getReadAt(), n.getCreatedAt());
    }
}
