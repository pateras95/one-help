package com.onehelp.backend.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.onehelp.backend.attendance.exception.AttendanceExpiredTokenException;
import com.onehelp.backend.attendance.exception.AttendanceInvalidTokenException;
import com.onehelp.backend.common.security.Hs256TokenSigner;
import com.onehelp.backend.common.security.JwtProperties;
import com.onehelp.backend.common.security.TokenSigner;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure unit tests (no Spring context, no database) of the QR token round trip — mirrors
 * {@code AccessTokenServiceTest}'s exact pattern: a real {@link Hs256TokenSigner} keyed
 * from a plain {@link JwtProperties} instance, no mocking of the signing/verification
 * primitives themselves.
 */
class QrTokenServiceTest {

    private static Hs256TokenSigner newSigner(String secret) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        return new Hs256TokenSigner(properties);
    }

    private static QrTokenService newService(String secret) {
        return new QrTokenService(newSigner(secret));
    }

    @Test
    void issuedTokenRoundTripsToTheOriginalClaims() {
        QrTokenService service = newService("a".repeat(32));
        UUID actionId = UUID.randomUUID();
        UUID organizerId = UUID.randomUUID();

        QrTokenService.IssuedQrToken issued = service.issue(actionId, organizerId);
        QrTokenService.QrTokenClaims claims = service.parse(issued.token());

        assertThat(claims.actionId()).isEqualTo(actionId);
        assertThat(claims.organizerId()).isEqualTo(organizerId);
        assertThat(claims.tokenId()).isEqualTo(issued.tokenId());
        assertThat(issued.expiresAt())
                .isEqualTo(issued.issuedAt().plus(QrTokenService.QR_TOKEN_TTL_MINUTES, ChronoUnit.MINUTES));
    }

    @Test
    void anExpiredTokenIsTranslatedToAttendanceExpiredTokenException() {
        // Built directly via Hs256TokenSigner (not QrTokenService.issue, which always
        // computes a future expiry) so the signed token's own exp claim is already in
        // the past — JJWT signs an already-expired token without complaint; only
        // verification enforces expiry.
        Hs256TokenSigner signer = newSigner("a".repeat(32));
        UUID actionId = UUID.randomUUID();
        UUID organizerId = UUID.randomUUID();
        Instant issuedAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Instant expiresAt = Instant.now().minus(30, ChronoUnit.MINUTES);
        Map<String, Object> claims = Map.of(
                "actionId", actionId.toString(),
                "organizerId", organizerId.toString(),
                "jti", UUID.randomUUID().toString());
        String expiredToken = signer.sign(claims, issuedAt, expiresAt);

        QrTokenService service = new QrTokenService(signer);

        assertThatThrownBy(() -> service.parse(expiredToken)).isInstanceOf(AttendanceExpiredTokenException.class);
    }

    @Test
    void aMalformedTokenIsRejected() {
        QrTokenService service = newService("a".repeat(32));

        assertThatThrownBy(() -> service.parse("not-a-jwt")).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    @Test
    void aTokenSignedWithADifferentKeyIsRejected() {
        QrTokenService issuer = newService("a".repeat(32));
        QrTokenService verifier = newService("b".repeat(32));
        String token = issuer.issue(UUID.randomUUID(), UUID.randomUUID()).token();

        assertThatThrownBy(() -> verifier.parse(token)).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    /** A structurally-valid, correctly-signed token that simply is not one of ours
     * (missing the actionId/organizerId/jti claims QrTokenService expects) — same
     * public {@code attendance.invalidToken} treatment as any other invalid token,
     * per {@link QrTokenService#parse}'s own Javadoc, never a 500. */
    @Test
    void aValidlySignedTokenMissingTheExpectedClaimsIsRejected() {
        Hs256TokenSigner signer = newSigner("a".repeat(32));
        String foreignToken =
                signer.sign(Map.of("sub", "someone-else"), Instant.now(), Instant.now().plusSeconds(600));
        QrTokenService service = new QrTokenService(signer);

        assertThatThrownBy(() -> service.parse(foreignToken)).isInstanceOf(AttendanceInvalidTokenException.class);
    }

    // Sanity check that TokenSigner itself really does allow signing an
    // already-expired token (the assumption anExpiredTokenIsTranslated... relies on).
    @Test
    void signingAnAlreadyExpiredTokenDoesNotThrow() {
        Hs256TokenSigner signer = newSigner("a".repeat(32));
        Instant past = Instant.now().minus(1, ChronoUnit.HOURS);

        assertThatThrownBy(() -> signer.verify(signer.sign(Map.of("sub", "x"), past, past.plusSeconds(1))))
                .isInstanceOf(TokenSigner.InvalidTokenException.class);
    }
}
