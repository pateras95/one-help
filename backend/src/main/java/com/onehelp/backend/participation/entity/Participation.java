package com.onehelp.backend.participation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A volunteer's relationship to a single {@code Action} — its own aggregate root, not
 * a child of {@code Action}, since its lifecycle (join/cancel) is driven by the
 * volunteer rather than the action (domain-model-and-state-machines.md §
 * Participation). {@code userId}/{@code actionId} are raw foreign keys (not JPA
 * relationships), matching the pattern already established by
 * {@code Action.organizationId}/{@code Organization.organizerUserId}.
 *
 * <p>The database also maintains a generated {@code active_confirmation_key} column
 * (V4__participations_schema.sql) enforcing "at most one CONFIRMED row per user per
 * action" as a second, independent line of defense behind the row-locked capacity
 * check in {@code ParticipationServiceImpl.join} — not mapped here since the
 * application never reads or writes it directly.
 */
@Entity
@Table(name = "participations")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Participation {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "action_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID actionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ParticipationStatus status = ParticipationStatus.CONFIRMED;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Participation() {
        // required by JPA
    }

    public Participation(UUID id, UUID userId, UUID actionId) {
        this.id = id;
        this.userId = userId;
        this.actionId = actionId;
    }
}
