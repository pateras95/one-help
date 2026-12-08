package com.onehelp.backend.activity.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onehelp.backend.activity.dto.ActivityLogResponse;
import com.onehelp.backend.activity.entity.ActivityLog;
import com.onehelp.backend.activity.repository.ActivityLogRepository;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.users.entity.User;
import com.onehelp.backend.users.repository.UserRepository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records and lists administrator actions. {@link #record} joins the caller's transaction. */
@Service
@Transactional
public class ActivityLogService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ActivityLogRepository repository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public ActivityLogService(ActivityLogRepository repository, UserRepository userRepository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    public void record(UUID actorUserId, String actionType, String targetType, UUID targetId, Map<String, Object> metadata) {
        String json = null;
        try {
            json = metadata == null || metadata.isEmpty() ? null : objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException ignored) {
            // keep the entry even if metadata cannot be serialized
        }
        repository.save(new ActivityLog(actorUserId, actionType, targetType, targetId, json));
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityLogResponse> list(Pageable pageable) {
        Page<ActivityLog> page = repository.findAll(pageable);
        List<UUID> actorIds = page.getContent().stream().map(ActivityLog::getActorUserId).distinct().toList();
        Map<UUID, User> actors = userRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.of(page.map(entry -> {
            User actor = actors.get(entry.getActorUserId());
            String name = actor == null ? null : (actor.getFirstName() + " " + actor.getLastName()).trim();
            return new ActivityLogResponse(
                    entry.getId(),
                    entry.getActorUserId(),
                    name,
                    entry.getActionType(),
                    entry.getTargetType(),
                    entry.getTargetId(),
                    parse(entry.getMetadataJson()),
                    entry.getCreatedAt());
        }));
    }

    private Map<String, Object> parse(String json) {
        if (json == null) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            return Collections.emptyMap();
        }
    }
}
