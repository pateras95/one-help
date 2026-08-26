package com.onehelp.backend.actions.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only audit trail of every {@link ActionModeration} transition — never
 * updated or deleted directly, only inserted. */
@Entity
@Table(name = "action_moderation_history")
@Getter
@Setter
public class ActionModerationHistory {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "action_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID actionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, length = 20)
    private ActionModerationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    private ActionModerationStatus toStatus;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "changed_by", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected ActionModerationHistory() {
        // required by JPA
    }

    public ActionModerationHistory(
            UUID id,
            UUID actionId,
            ActionModerationStatus fromStatus,
            ActionModerationStatus toStatus,
            String reason,
            UUID changedBy,
            Instant changedAt) {
        this.id = id;
        this.actionId = actionId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.reason = reason;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }
}
