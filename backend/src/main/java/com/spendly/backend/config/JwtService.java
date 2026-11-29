package com.spendly.backend.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    /** Access token expiry — 15 minutes. */
    public static final long ACCESS_TOKEN_TTL_SECONDS = 15L * 60L;
    /** Refresh token expiry — 30 days. */
    public static final long REFRESH_TOKEN_TTL_SECONDS = 30L * 24L * 60L * 60L;

    private static final String REFRESH_TYP = "refresh";

    private final SecretKey accessKey;
    private final SecretKey refreshKey;
    private final String issuer;

    public JwtService(@Value("${spendly.jwt.secret}") String secret,
                      @Value("${spendly.jwt.refresh-secret}") String refreshSecret,
                      @Value("${spendly.jwt.issuer}") String issuer) {
        this.accessKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.refreshKey = Keys.hmacShaKeyFor(refreshSecret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
    }

    /**
     * Issue an HS256 access JWT for the given user id (15-minute TTL).
     * Used by auth endpoints to mint access tokens after register/login/refresh.
     */
    public String issue(UUID userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ACCESS_TOKEN_TTL_SECONDS, ChronoUnit.SECONDS)))
                .signWith(accessKey)
                .compact();
    }

    /**
     * Parse an HS256 access JWT and return the subject as a UUID (the user id).
     * Throws if the token is invalid, expired, or the subject is not a UUID.
     */
    public UUID parseUserId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(accessKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return UUID.fromString(claims.getSubject());
    }

    /**
     * Mint a refresh JWT for the given user id with the given jti (refresh-token row id).
     * Signed with a distinct secret from access tokens so a leaked access-token secret
     * does not compromise refresh tokens.
     */
    public String mintRefreshToken(UUID userId, UUID jti) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .id(jti.toString())
                .claim("typ", REFRESH_TYP)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(REFRESH_TOKEN_TTL_SECONDS, ChronoUnit.SECONDS)))
                .signWith(refreshKey)
                .compact();
    }

    /**
     * Mint a refresh JWT with a caller-supplied expiry (used by tests to construct
     * already-expired tokens). Still signed with the refresh key and carries the
     * {@code typ=refresh} claim.
     */
    public String mintRefreshTokenWithExpiry(UUID userId, UUID jti, Instant expiresAt) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .id(jti.toString())
                .claim("typ", REFRESH_TYP)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(refreshKey)
                .compact();
    }

    /**
     * Parse a refresh JWT. Enforces signature, issuer, and {@code typ=refresh}.
     * Returns the embedded userId + jti. Throws {@link JwtException} on any failure
     * (bad signature, wrong typ, expired, malformed).
     */
    public ParsedRefresh parseRefreshToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(refreshKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Object typ = claims.get("typ");
        if (!REFRESH_TYP.equals(typ)) {
            throw new JwtException("refresh token has wrong typ claim: " + typ);
        }
        UUID userId = UUID.fromString(claims.getSubject());
        UUID jti = UUID.fromString(claims.getId());
        return new ParsedRefresh(userId, jti);
    }

    /**
     * Parse a refresh JWT without failing on expiry. Signature + typ are still validated;
     * only the exp check is skipped. Used by /logout which must be idempotent even for
     * expired tokens so the client can always "clean up" its state.
     */
    public ParsedRefresh parseRefreshTokenAllowExpired(String token) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(refreshKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (io.jsonwebtoken.ExpiredJwtException expired) {
            claims = expired.getClaims();
        }
        Object typ = claims.get("typ");
        if (!REFRESH_TYP.equals(typ)) {
            throw new JwtException("refresh token has wrong typ claim: " + typ);
        }
        UUID userId = UUID.fromString(claims.getSubject());
        UUID jti = UUID.fromString(claims.getId());
        return new ParsedRefresh(userId, jti);
    }

    public record ParsedRefresh(UUID userId, UUID jti) {
    }
}
