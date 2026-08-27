package com.onehelp.backend.attendance.service;

import com.onehelp.backend.attendance.exception.AttendanceExpiredTokenException;
import com.onehelp.backend.attendance.exception.AttendanceInvalidTokenException;
import com.onehelp.backend.common.security.TokenSigner;
import io.jsonwebtoken.ExpiredJwtException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies the volunteer-facing QR check-in token (ADR-6): a signed HS256
 * JWT (reusing the same {@link TokenSigner} the access token uses — ADR-2), carrying
 * only {@code actionId}/{@code organizerId}/{@code jti} — no participant PII, no
 * access/refresh token material. The database's own {@code qr_check_in_tokens} row
 * (the "current token pointer," see {@link com.onehelp.backend.attendance.entity.QrCheckInToken})
 * is what makes a regenerated token invalidate the previous one even before it
 * expires — the JWT's own signature/expiry alone cannot express that, so callers must
 * additionally compare {@link QrTokenClaims#tokenId()} against the action's current
 * row (see {@code AttendanceServiceImpl}).
 */
@Service
public class QrTokenService {

    /** Explicit, documented constant (business-rules.md § QR token) — matches the
     * value the frontend mock already used, now backend-authoritative. */
    public static final int QR_TOKEN_TTL_MINUTES = 10;

    private static final String CLAIM_ACTION_ID = "actionId";
    private static final String CLAIM_ORGANIZER_ID = "organizerId";

    private final TokenSigner tokenSigner;

    public QrTokenService(TokenSigner tokenSigner) {
        this.tokenSigner = tokenSigner;
    }

    public IssuedQrToken issue(UUID actionId, UUID organizerId) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(QR_TOKEN_TTL_MINUTES, ChronoUnit.MINUTES);
        UUID tokenId = UUID.randomUUID();
        Map<String, Object> claims = Map.of(
                CLAIM_ACTION_ID, actionId.toString(),
                CLAIM_ORGANIZER_ID, organizerId.toString(),
                "jti", tokenId.toString());
        String token = tokenSigner.sign(claims, issuedAt, expiresAt);
        return new IssuedQrToken(token, tokenId, issuedAt, expiresAt);
    }

    /**
     * @throws AttendanceExpiredTokenException if the token's signature is valid but it has expired
     * @throws AttendanceInvalidTokenException if the token is malformed or its signature does not verify
     */
    public QrTokenClaims parse(String token) {
        Map<String, Object> claims;
        try {
            claims = tokenSigner.verify(token);
        } catch (TokenSigner.InvalidTokenException ex) {
            if (ex.getCause() instanceof ExpiredJwtException) {
                throw new AttendanceExpiredTokenException();
            }
            throw new AttendanceInvalidTokenException();
        }
        try {
            UUID actionId = UUID.fromString((String) claims.get(CLAIM_ACTION_ID));
            UUID organizerId = UUID.fromString((String) claims.get(CLAIM_ORGANIZER_ID));
            UUID tokenId = UUID.fromString((String) claims.get("jti"));
            return new QrTokenClaims(actionId, organizerId, tokenId);
        } catch (RuntimeException ex) {
            // A structurally-valid, correctly-signed JWT that is nonetheless not one
            // of ours (e.g. an access token presented here by mistake) — same public
            // treatment as any other invalid token, never a 500.
            throw new AttendanceInvalidTokenException();
        }
    }

    public record IssuedQrToken(String token, UUID tokenId, Instant issuedAt, Instant expiresAt) {}

    public record QrTokenClaims(UUID actionId, UUID organizerId, UUID tokenId) {}
}
