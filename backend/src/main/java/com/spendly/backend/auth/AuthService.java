package com.spendly.backend.auth;

import com.spendly.backend.auth.dto.AuthResponse;
import com.spendly.backend.auth.dto.ForgotPasswordRequest;
import com.spendly.backend.auth.dto.LoginRequest;
import com.spendly.backend.auth.dto.LogoutRequest;
import com.spendly.backend.auth.dto.RefreshRequest;
import com.spendly.backend.auth.dto.RefreshResponse;
import com.spendly.backend.auth.dto.RegisterRequest;
import com.spendly.backend.auth.dto.UserDto;
import com.spendly.backend.config.JwtService;
import com.spendly.backend.users.UserEntity;
import com.spendly.backend.users.UserRepository;
import com.spendly.backend.users.events.UserRegisteredEvent;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * A valid BCrypt hash of an unknown-to-anyone random string, generated once at
     * service construction. Used as the dummy comparator on the "unknown email" and
     * "empty hash" login paths so wall-clock timing stays roughly constant with the
     * "bad password" path. This mitigates user-enumeration timing attacks.
     *
     * Generating per-process (not per-request) means we don't pay a BCrypt on every
     * request — the hash is produced once and reused. The string itself is NOT a
     * secret: a leak only reveals a random byte-sequence.
     */
    private final String dummyHash;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.eventPublisher = eventPublisher;
        // One-time cost at startup, not per-request. The input isn't a password that
        // anyone needs to verify — it's just filler so BCrypt accepts the hash shape.
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public AuthResponse register(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException("email already registered");
        }

        String hash = passwordEncoder.encode(req.password());
        UserEntity user = userRepository.saveAndFlush(
                new UserEntity(UUID.randomUUID(), email, hash));

        // Publish the domain event BEFORE returning tokens — the settings listener
        // seeds defaults synchronously inside this transaction, so by the time the
        // client gets its tokens, GET /settings will return the seeded row.
        eventPublisher.publishEvent(new UserRegisteredEvent(user.getId()));

        return mintAuthResponseFor(user);
    }

    public AuthResponse login(LoginRequest req) {
        String email = normalizeEmail(req.email());
        Optional<UserEntity> maybeUser = userRepository.findByEmail(email);

        if (maybeUser.isEmpty()) {
            // Unknown email: still run BCrypt to keep timing roughly constant with the
            // "bad password" branch. This mitigates user-enumeration timing attacks.
            passwordEncoder.matches(req.password(), dummyHash);
            throw new InvalidCredentialsException("invalid credentials");
        }

        UserEntity user = maybeUser.get();
        String hash = user.getPasswordHash();

        // Empty-hash rows (e.g. inserted by legacy code before V6, or by future
        // social-login flows that don't set a password) cannot login via password.
        // Still run the dummy compare for timing-shape consistency.
        if (hash == null || hash.isEmpty()) {
            passwordEncoder.matches(req.password(), dummyHash);
            throw new InvalidCredentialsException("invalid credentials");
        }

        if (!passwordEncoder.matches(req.password(), hash)) {
            throw new InvalidCredentialsException("invalid credentials");
        }

        return mintAuthResponseFor(user);
    }

    public RefreshResponse refresh(RefreshRequest req) {
        JwtService.ParsedRefresh parsed;
        try {
            parsed = jwtService.parseRefreshToken(req.refreshToken());
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidCredentialsException("invalid refresh token");
        }

        RefreshTokenEntity existing = refreshTokenRepository.findById(parsed.jti())
                .orElseThrow(() -> new InvalidCredentialsException("invalid refresh token"));

        if (!existing.isActive()) {
            throw new InvalidCredentialsException("invalid refresh token");
        }
        if (!existing.getUserId().equals(parsed.userId())) {
            // Token signed with our key but the embedded userId doesn't match the DB row.
            // Treat as invalid — this should never happen under normal operation.
            throw new InvalidCredentialsException("invalid refresh token");
        }

        // Rotate: revoke the existing row, insert a fresh one.
        existing.setRevokedAt(OffsetDateTime.now(ZoneOffset.UTC));
        refreshTokenRepository.saveAndFlush(existing);

        UUID userId = parsed.userId();
        UUID newJti = UUID.randomUUID();
        refreshTokenRepository.saveAndFlush(new RefreshTokenEntity(newJti, userId));

        String accessToken = jwtService.issue(userId);
        String newRefreshToken = jwtService.mintRefreshToken(userId, newJti);
        return new RefreshResponse(accessToken, newRefreshToken, JwtService.ACCESS_TOKEN_TTL_SECONDS);
    }

    public void logout(LogoutRequest req) {
        // Logout is idempotent and must succeed even for malformed or expired tokens
        // so the client can always "clean up". We silently swallow parse failures and
        // revoke whatever we can find.
        JwtService.ParsedRefresh parsed;
        try {
            parsed = jwtService.parseRefreshTokenAllowExpired(req.refreshToken());
        } catch (JwtException | IllegalArgumentException e) {
            return;
        }

        refreshTokenRepository.findById(parsed.jti()).ifPresent(row -> {
            if (row.isActive()) {
                row.setRevokedAt(OffsetDateTime.now(ZoneOffset.UTC));
                refreshTokenRepository.saveAndFlush(row);
            }
        });
    }

    /**
     * Forgot-password stub. Currently just logs at INFO level — a follow-up ticket will
     * wire an email provider. By design, this method ALWAYS succeeds regardless of
     * whether the submitted email corresponds to a real user, to avoid leaking the
     * presence or absence of accounts.
     */
    public void forgotPassword(ForgotPasswordRequest req) {
        String email = normalizeEmail(req.email());
        boolean exists = userRepository.existsByEmail(email);
        // Do NOT log the plaintext email at INFO — logs are often less protected than the DB.
        // Log only an opaque "known" / "unknown" classification plus a hash-prefix for ops.
        log.info("forgot-password requested for emailExists={} (email-prefix={}...)",
                exists, email.substring(0, Math.min(3, email.length())));
    }

    private AuthResponse mintAuthResponseFor(UserEntity user) {
        UUID jti = UUID.randomUUID();
        refreshTokenRepository.saveAndFlush(new RefreshTokenEntity(jti, user.getId()));
        String accessToken = jwtService.issue(user.getId());
        String refreshToken = jwtService.mintRefreshToken(user.getId(), jti);
        return new AuthResponse(
                accessToken,
                refreshToken,
                JwtService.ACCESS_TOKEN_TTL_SECONDS,
                new UserDto(user.getId(), user.getEmail()));
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }
}
