package com.onehelp.backend.notifications.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An in-app notification for one user. {@code type} + {@code paramsJson} are localized by the frontend. */
@Entity
@Table(name = "notifications")
@Getter
@Setter
public class Notification {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "type", nullable = false, length = 50, updatable = false)
    private String type;

    @Column(name = "params_json", columnDefinition = "TEXT", updatable = false)
    private String paramsJson;

    @Column(name = "link", length = 255, updatable = false)
    private String link;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
        // required by JPA
    }

    public Notification(UUID userId, String type, String paramsJson, String link) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.type = type;
        this.paramsJson = paramsJson;
        this.link = link;
        this.createdAt = Instant.now();
    }
}
