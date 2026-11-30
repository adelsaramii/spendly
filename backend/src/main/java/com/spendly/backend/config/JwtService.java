package com.spendly.backend.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Set;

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
    private static final String PLACEHOLDER_PREFIX = "dev-only-";
    private static final Set<String> NON_PROD_PROFILES = Set.of("dev", "test");

    private final SecretKey accessKey;
    private final SecretKey refreshKey;
    private final String issuer;

    public JwtService(@Value("${spendly.jwt.secret}") String secret,
                      @Value("${spendly.jwt.refresh-secret}") String refreshSecret,
                      @Value("${spendly.jwt.issuer}") String issuer,
                      Environment environment) {
        assertSecretNotPlaceholder("spendly.jwt.secret", secret, environment);
        assertSecretNotPlaceholder("spendly.jwt.refresh-secret", refreshSecret, environment);
        this.accessKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.refreshKey = Keys.hmacShaKeyFor(refreshSecret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
    }

    /**
     * Fail fast on startup if a {@code dev-only-...} placeholder secret is loaded with
     * anything other than a pure non-prod profile set. Guards against the CWE-1188
     * scenario where {@code SPENDLY_JWT_SECRET} is unset in production and the
     * application.yml default silently signs tokens with a secret anyone with git
     * access knows.
     *
     * <p>Semantics: the placeholder is admitted only when every active profile is in
     * {@link #NON_PROD_PROFILES} AND at least one profile is active. {@code dev,prod}
     * must NOT admit the placeholder (any-match semantics would, which is why we use
     * {@code allMatch} with a non-empty guard).
     */
    private static void assertSecretNotPlaceholder(String propertyName, String value, Environment environment) {
        if (value == null || !value.startsWith(PLACEHOLDER_PREFIX)) {
            return;
        }
        String[] activeProfiles = environment.getActiveProfiles();
        boolean allNonProd = activeProfiles.length > 0
                && Arrays.stream(activeProfiles).allMatch(NON_PROD_PROFILES::contains);
        if (!allNonProd) {
            throw new IllegalStateException(
                    "Refusing to start: " + propertyName + " is set to a dev-only placeholder value. "
                            + "Set the environment variable to a 32+ byte secret, or run with spring.profiles.active=dev."
            );
        }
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
