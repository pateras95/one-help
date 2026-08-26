package com.onehelp.backend.actions.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 1:1 child of {@link Action} — {@code actionId} is both the primary key and the
 * foreign key (ADR-7), created eagerly at action-creation time, always
 * {@code PENDING_REVIEW} for an organizer-created action. Admin-managed, distinct
 * from the organizer-managed {@link ActionLifecycleStatus}.
 */
@Entity
@Table(name = "action_moderation")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class ActionModeration {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "action_id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID actionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ActionModerationStatus status = ActionModerationStatus.PENDING_REVIEW;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "reviewed_by", columnDefinition = "CHAR(36)")
    private UUID reviewedBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ActionModeration() {
        // required by JPA
    }

    public ActionModeration(UUID actionId) {
        this.actionId = actionId;
    }
}
