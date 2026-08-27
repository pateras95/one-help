package com.onehelp.backend.attendance.entity;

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
 * A volunteer's actual presence at an {@link com.onehelp.backend.actions.entity.Action}
 * — distinct from {@code Participation}, which only records who joined. {@code
 * participationId}/{@code actionId}/{@code userId} are raw foreign keys (not JPA
 * relationships), matching the pattern already established throughout this codebase.
 * {@code actionId}/{@code userId} are denormalized copies of the owning participation's
 * own fields (never independently updated) — kept so an attendance row can be queried
 * directly by action or by user without a join back through {@code participations}.
 *
 * <p>At most one {@link Attendance} row ever exists per participation (a database
 * {@code UNIQUE} constraint on {@code participation_id} is the final guarantee — see
 * database-schema.md § attendance, ADR-15). See
 * docs/backend-architecture/database-schema.md § attendance for the physical schema
 * this entity maps onto.
 */
@Entity
@Table(name = "attendance")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Attendance {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "participation_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID participationId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "action_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID actionId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceStatus status = AttendanceStatus.CHECKED_IN;

    @Column(name = "checked_in_at", nullable = false)
    private Instant checkedInAt;

    @Column(name = "checked_out_at")
    private Instant checkedOutAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "check_in_method", nullable = false, length = 10, updatable = false)
    private CheckInMethod checkInMethod;

    /** Required for {@link CheckInMethod#MANUAL}, forbidden for {@link CheckInMethod#QR}
     * — enforced by {@code chk_attendance_recorded_by_matches_method}. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "recorded_by_organizer_id", columnDefinition = "CHAR(36)", updatable = false)
    private UUID recordedByOrganizerId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Attendance() {
        // required by JPA
    }

    public Attendance(UUID id, UUID participationId, UUID actionId, UUID userId, CheckInMethod checkInMethod) {
        this.id = id;
        this.participationId = participationId;
        this.actionId = actionId;
        this.userId = userId;
        this.checkInMethod = checkInMethod;
    }
}
