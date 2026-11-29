package com.spendly.backend.auth;

import com.spendly.backend.config.JwtService;
import com.spendly.backend.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        // Clean every table the auth flow touches (plus the FK-cascade reach) without
        // dropping schema — Flyway has already migrated.
        jdbc.execute("truncate table refresh_tokens, user_settings, expenses, categories, users restart identity cascade");
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> post(String path, Map<String, Object> body) {
        return restTemplate.exchange(
                path,
                HttpMethod.POST,
                new HttpEntity<>(body, jsonHeaders()),
                Map.class);
    }

    private Map<String, Object> registerBody(String email, String password) {
        Map<String, Object> m = new HashMap<>();
        m.put("email", email);
        m.put("password", password);
        return m;
    }

    private Map<String, Object> refreshBody(String refreshToken) {
        Map<String, Object> m = new HashMap<>();
        m.put("refresh_token", refreshToken);
        return m;
    }

    // --- /register -------------------------------------------------------------

    // 1. Satisfies ac_2dfebab5 at the HTTP layer: register emits UserRegisteredEvent,
    //    which seeds a user_settings row synchronously.
    @Test
    void register_withNewEmail_201_andSeedsSettings() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/register",
                registerBody("alice@example.com", "correcthorsebatterystaple"));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body).containsKeys("access_token", "refresh_token", "expires_in", "user");
        assertThat(body.get("access_token")).isInstanceOf(String.class);
        assertThat(body.get("refresh_token")).isInstanceOf(String.class);
        assertThat(((String) body.get("access_token"))).isNotBlank();
        assertThat(((String) body.get("refresh_token"))).isNotBlank();
        assertThat(((Number) body.get("expires_in")).longValue()).isEqualTo(JwtService.ACCESS_TOKEN_TTL_SECONDS);

        @SuppressWarnings("unchecked")
        Map<String, Object> user = (Map<String, Object>) body.get("user");
        assertThat(user).isNotNull();
        assertThat(user.get("email")).isEqualTo("alice@example.com");
        UUID userId = UUID.fromString(user.get("id").toString());

        // The UserRegisteredEvent listener should have seeded one defaults row.
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select currency_code, locale, dark_mode from user_settings where user_id = ?",
                userId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("currency_code").toString().trim()).isEqualTo("USD");
        assertThat(rows.get(0).get("locale")).isEqualTo("en-US");
        assertThat(rows.get(0).get("dark_mode")).isEqualTo(false);
    }

    @Test
    void register_withDuplicateEmail_409() {
        post("/api/v1/auth/register", registerBody("dup@example.com", "password123"));

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/register",
                registerBody("dup@example.com", "password123"));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().get("error")).isEqualTo("email_already_registered");
    }

    @Test
    void register_withShortPassword_400() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/register",
                registerBody("short@example.com", "short"));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().get("error")).isEqualTo("bad_request");
        assertThat(resp.getBody().get("message").toString()).contains("password");
    }

    // --- /login ---------------------------------------------------------------

    @Test
    void login_withValidCredentials_200() {
        post("/api/v1/auth/register", registerBody("bob@example.com", "password1234"));

        Map<String, Object> body = new HashMap<>();
        body.put("email", "bob@example.com");
        body.put("password", "password1234");

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/login", body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().get("access_token")).isInstanceOf(String.class);
        assertThat(resp.getBody().get("refresh_token")).isInstanceOf(String.class);
        assertThat(((Number) resp.getBody().get("expires_in")).longValue())
                .isEqualTo(JwtService.ACCESS_TOKEN_TTL_SECONDS);
    }

    @Test
    void login_withBadPassword_401() {
        post("/api/v1/auth/register", registerBody("carol@example.com", "correcthorse"));

        Map<String, Object> body = new HashMap<>();
        body.put("email", "carol@example.com");
        body.put("password", "wrong-password");

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/login", body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().get("error")).isEqualTo("invalid_credentials");
    }

    @Test
    void login_withUnknownEmail_401() {
        Map<String, Object> body = new HashMap<>();
        body.put("email", "nobody@example.com");
        body.put("password", "password1234");

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/login", body);

        // Same status + error code as bad-password: callers cannot distinguish
        // "unknown email" from "bad password" (non-enumerable).
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().get("error")).isEqualTo("invalid_credentials");
    }

    // --- /refresh -------------------------------------------------------------

    @Test
    void refresh_withValidToken_200_andRotates() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> reg = post("/api/v1/auth/register",
                registerBody("dave@example.com", "password1234"));
        String oldRefresh = reg.getBody().get("refresh_token").toString();
        JwtService.ParsedRefresh oldParsed = jwtService.parseRefreshToken(oldRefresh);

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/refresh", refreshBody(oldRefresh));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String newRefresh = resp.getBody().get("refresh_token").toString();
        assertThat(newRefresh).isNotEqualTo(oldRefresh);

        // Old row should be revoked.
        RefreshTokenEntity oldRow = refreshTokenRepository.findById(oldParsed.jti()).orElseThrow();
        assertThat(oldRow.getRevokedAt()).isNotNull();
        assertThat(oldRow.isActive()).isFalse();

        // New row should exist and be active.
        JwtService.ParsedRefresh newParsed = jwtService.parseRefreshToken(newRefresh);
        RefreshTokenEntity newRow = refreshTokenRepository.findById(newParsed.jti()).orElseThrow();
        assertThat(newRow.isActive()).isTrue();
    }

    @Test
    void refresh_withRevokedToken_401() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> reg = post("/api/v1/auth/register",
                registerBody("eve@example.com", "password1234"));
        String oldRefresh = reg.getBody().get("refresh_token").toString();

        // First refresh — succeeds and revokes oldRefresh.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> ok = post("/api/v1/auth/refresh", refreshBody(oldRefresh));
        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Replay the same (now revoked) token — must 401.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> replay = post("/api/v1/auth/refresh", refreshBody(oldRefresh));
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(replay.getBody().get("error")).isEqualTo("invalid_credentials");
    }

    @Test
    void refresh_withExpiredToken_401() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> reg = post("/api/v1/auth/register",
                registerBody("frank@example.com", "password1234"));
        UUID userId = UUID.fromString(
                ((Map<?, ?>) reg.getBody().get("user")).get("id").toString());

        // Mint a refresh token that is already expired. The jti is not persisted —
        // we never got to the point of writing a row for it. The handler must still
        // 401 (expired JWT), not 500 or 200.
        UUID jti = UUID.randomUUID();
        String expiredRefresh = jwtService.mintRefreshTokenWithExpiry(
                userId, jti, Instant.now().minus(1, ChronoUnit.MINUTES));

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = post("/api/v1/auth/refresh", refreshBody(expiredRefresh));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(resp.getBody().get("error")).isEqualTo("invalid_credentials");
    }

    // --- /logout --------------------------------------------------------------

    @Test
    void logout_revokesRefreshToken() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> reg = post("/api/v1/auth/register",
                registerBody("grace@example.com", "password1234"));
        String refresh = reg.getBody().get("refresh_token").toString();

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> out = post("/api/v1/auth/logout", refreshBody(refresh));
        assertThat(out.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Subsequent /refresh with the logged-out token → 401.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> refr = post("/api/v1/auth/refresh", refreshBody(refresh));
        assertThat(refr.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logout_isIdempotent() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> reg = post("/api/v1/auth/register",
                registerBody("heidi@example.com", "password1234"));
        String refresh = reg.getBody().get("refresh_token").toString();

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> out1 = post("/api/v1/auth/logout", refreshBody(refresh));
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> out2 = post("/api/v1/auth/logout", refreshBody(refresh));

        assertThat(out1.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(out2.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    // --- /forgot-password -----------------------------------------------------

    @Test
    void forgotPassword_withAnyEmail_202() {
        // Known user.
        post("/api/v1/auth/register", registerBody("ivan@example.com", "password1234"));
        Map<String, Object> knownBody = new HashMap<>();
        knownBody.put("email", "ivan@example.com");
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> known = post("/api/v1/auth/forgot-password", knownBody);
        assertThat(known.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        // Unknown user — must also 202 (no enumeration).
        Map<String, Object> unknownBody = new HashMap<>();
        unknownBody.put("email", "mallory@example.com");
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> unknown = post("/api/v1/auth/forgot-password", unknownBody);
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    }
}
