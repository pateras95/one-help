package com.onehelp.backend.attendance.entity;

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

/**
 * The server-side "current token pointer" for one {@link
 * com.onehelp.backend.actions.entity.Action} (ADR-6) — NOT the signed JWT itself
 * (which is never persisted, only ever returned once to the issuing organizer) and NOT
 * a history table: at most one row exists per action, always overwritten on
 * regenerate. {@code tokenId} matches the currently-valid JWT's {@code jti} claim —
 * this is what makes regenerating a QR code invalidate the previous one even though it
 * has not yet expired (a scanned token's {@code jti} must match this row's {@code
 * token_id} exactly). No {@code version}/audit-timestamp pair beyond {@code
 * issuedAt}/{@code expiresAt} — an upsert always fully replaces the row.
 *
 * <p>Never exposed to any API response directly — only {@link
 * com.onehelp.backend.attendance.dto.QrSessionResponse}'s opaque {@code token} string
 * (the signed JWT) ever reaches the frontend.
 */
@Entity
@Table(name = "qr_check_in_tokens")
@Getter
@Setter
public class QrCheckInToken {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "action_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID actionId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_id", columnDefinition = "CHAR(36)", nullable = false)
    private UUID tokenId;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "issued_by_organizer_id", columnDefinition = "CHAR(36)", nullable = false)
    private UUID issuedByOrganizerId;

    protected QrCheckInToken() {
        // required by JPA
    }

    public QrCheckInToken(UUID actionId) {
        this.actionId = actionId;
    }
}
