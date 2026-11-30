package com.spendly.backend.auth;

import com.spendly.backend.auth.dto.AuthResponse;
import com.spendly.backend.auth.dto.ForgotPasswordRequest;
import com.spendly.backend.auth.dto.LoginRequest;
import com.spendly.backend.auth.dto.LogoutRequest;
import com.spendly.backend.auth.dto.RefreshRequest;
import com.spendly.backend.auth.dto.RefreshResponse;
import com.spendly.backend.auth.dto.RegisterRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public (no JWT required) authentication endpoints.
 *
 * <p>All endpoints under {@code /api/v1/auth/**} are whitelisted in
 * {@link com.spendly.backend.config.SecurityConfig}. They are the mechanism by
 * which clients obtain a JWT; requiring one to call them would be circular.
 *
 * <p>Error-shape contract: on any failure these endpoints return a body of
 * {@code {error: string, message: string, timestamp: string}} — handled
 * by {@link com.spendly.backend.common.GlobalExceptionHandler}.
 *
 * <p>Rate limiting (CWE-307): each endpoint checks {@link AuthRateLimiter}
 * with a sensible per-IP (and per-email where relevant) quota before doing
 * any work. On exhaustion the handler throws {@link RateLimitExceededException}
 * which GlobalExceptionHandler translates to {@code 429 + Retry-After}.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final long WINDOW_SECONDS = 60L;

    // Per-email: login. Attacker who rotates IPs still can't brute one account.
    private static final int LOGIN_PER_EMAIL_LIMIT = 10;
    // Per-IP: login. Attacker brute-forcing many accounts from one IP is also capped.
    private static final int LOGIN_PER_IP_LIMIT = 30;
    // Per-email: forgot-password. Email provider isn't amplified.
    private static final int FORGOT_PASSWORD_PER_EMAIL_LIMIT = 5;
    private static final int FORGOT_PASSWORD_PER_IP_LIMIT = 10;
    // Per-IP: refresh. Legitimate clients only refresh ~every 15 min; 30/min leaves
    // headroom for N tabs/devices behind a shared NAT while still bounding guessing.
    private static final int REFRESH_PER_IP_LIMIT = 30;
    // Per-IP: register. Signup-abuse cap.
    private static final int REGISTER_PER_IP_LIMIT = 10;

    private final AuthService service;
    private final AuthRateLimiter rateLimiter;

    public AuthController(AuthService service, AuthRateLimiter rateLimiter) {
        this.service = service;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Register a new user. 201 + token pair on success, 409 if email already registered,
     * 400 on validation failure.
     *
     * <p>Publishes {@code UserRegisteredEvent} after insert so the settings module can
     * seed defaults in the same transaction (satisfies {@code ac_2dfebab5}).
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req,
                                                 HttpServletRequest httpRequest) {
        enforce("register:ip:" + remoteAddr(httpRequest), REGISTER_PER_IP_LIMIT);
        AuthResponse body = service.register(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /**
     * Login. 200 + token pair on valid credentials. 401 for BOTH bad password and
     * unknown email (identical response — the caller cannot distinguish). BCrypt is
     * also run on the unknown-email path so wall-clock timing is roughly constant.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest req,
                                              HttpServletRequest httpRequest) {
        enforce("login:ip:" + remoteAddr(httpRequest), LOGIN_PER_IP_LIMIT);
        enforce("login:email:" + req.email().toLowerCase(), LOGIN_PER_EMAIL_LIMIT);
        return ResponseEntity.ok(service.login(req));
    }

    /**
     * Rotate a refresh token. 200 + new token pair on success. 401 for any failure
     * (expired, revoked, malformed, unknown jti) — opaque to the caller.
     *
     * <p>The old refresh row is marked revoked before the new one is issued, so a
     * stolen-and-replayed refresh token is single-use.
     */
    @PostMapping("/refresh")
    public ResponseEntity<RefreshResponse> refresh(@Valid @RequestBody RefreshRequest req,
                                                   HttpServletRequest httpRequest) {
        enforce("refresh:ip:" + remoteAddr(httpRequest), REFRESH_PER_IP_LIMIT);
        return ResponseEntity.ok(service.refresh(req));
    }

    /**
     * Logout. Always 204, even for malformed or already-revoked tokens — logout is
     * idempotent so the client can always "clean up" its state. Requires the refresh
     * token in the body; the access token is NOT required (it may already be expired).
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest req) {
        service.logout(req);
        return ResponseEntity.noContent().build();
    }

    /**
     * Forgot-password. Always returns 202 regardless of whether the email exists, to
     * avoid user-enumeration. <strong>STUB for this ticket</strong>: no email is sent;
     * the service just logs the request. A follow-up ticket will wire a real email
     * provider. The HTTP contract is already final — clients can ship against it now.
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest req,
                                               HttpServletRequest httpRequest) {
        enforce("forgot:ip:" + remoteAddr(httpRequest), FORGOT_PASSWORD_PER_IP_LIMIT);
        enforce("forgot:email:" + req.email().toLowerCase(), FORGOT_PASSWORD_PER_EMAIL_LIMIT);
        service.forgotPassword(req);
        return ResponseEntity.accepted().build();
    }

    private void enforce(String key, int limit) {
        if (!rateLimiter.tryAcquire(key, limit, WINDOW_SECONDS)) {
            throw new RateLimitExceededException(rateLimiter.retryAfterSeconds(key, WINDOW_SECONDS));
        }
    }

    private static String remoteAddr(HttpServletRequest request) {
        // Prefer X-Forwarded-For when behind a trusted proxy. getRemoteAddr() otherwise.
        // No trust boundary configured yet, so we read the raw remote addr.
        String addr = request.getRemoteAddr();
        return addr != null ? addr : "unknown";
    }
}
