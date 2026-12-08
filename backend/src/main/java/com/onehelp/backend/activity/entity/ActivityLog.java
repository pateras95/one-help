package com.onehelp.backend.activity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One append-only row of the administrator activity log. */
@Entity
@Table(name = "admin_activity_log")
@Getter
public class ActivityLog {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "actor_user_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID actorUserId;

    @Column(name = "action_type", nullable = false, length = 50, updatable = false)
    private String actionType;

    @Column(name = "target_type", nullable = false, length = 20, updatable = false)
    private String targetType;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "target_id", columnDefinition = "CHAR(36)", updatable = false)
    private UUID targetId;

    @Column(name = "metadata_json", columnDefinition = "TEXT", updatable = false)
    private String metadataJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ActivityLog() {
        // required by JPA
    }

    public ActivityLog(UUID actorUserId, String actionType, String targetType, UUID targetId, String metadataJson) {
        this.id = UUID.randomUUID();
        this.actorUserId = actorUserId;
        this.actionType = actionType;
        this.targetType = targetType;
        this.targetId = targetId;
        this.metadataJson = metadataJson;
        this.createdAt = Instant.now();
    }
}
