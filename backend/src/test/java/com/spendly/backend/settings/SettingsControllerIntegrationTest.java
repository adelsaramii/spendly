package com.spendly.backend.settings;

import com.spendly.backend.config.JwtService;
import com.spendly.backend.users.UserEntity;
import com.spendly.backend.users.UserRepository;
import com.spendly.backend.users.events.UserRegisteredEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SettingsControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSettingsRepository userSettingsRepository;

    @Autowired
    private UserSettingsService userSettingsService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private JdbcTemplate jdbc;

    private UserEntity userA;
    private UserEntity userB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        // Clean slate without dropping tables (Flyway already migrated).
        jdbc.execute("truncate table user_settings, expenses, categories, users restart identity cascade");

        userA = userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), "a@example.com"));
        userB = userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), "b@example.com"));
        tokenA = jwtService.issue(userA.getId());
        tokenB = jwtService.issue(userB.getId());
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> getSettings(String token) {
        return restTemplate.exchange(
                "/api/v1/settings",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)),
                Map.class);
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> putSettings(String token, Map<String, Object> body) {
        return restTemplate.exchange(
                "/api/v1/settings",
                HttpMethod.PUT,
                new HttpEntity<>(body, authHeaders(token)),
                Map.class);
    }

    private Map<String, Object> settingsBody(String currencyCode, String locale, Boolean darkMode) {
        Map<String, Object> body = new HashMap<>();
        if (currencyCode != null) body.put("currency_code", currencyCode);
        if (locale != null) body.put("locale", locale);
        if (darkMode != null) body.put("dark_mode", darkMode);
        return body;
    }

    // ac_0ef215d5 — GET with no row yet returns defaults
    @Test
    void getSettings_withNoRowYet_returnsDefaults() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = getSettings(tokenA);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body).containsKeys("currency_code", "locale", "dark_mode");
        assertThat(body.get("currency_code")).isEqualTo("USD");
        assertThat(body.get("locale")).isEqualTo("en-US");
        assertThat(body.get("dark_mode")).isEqualTo(false);

        // No row was created on GET.
        assertThat(userSettingsRepository.findById(userA.getId())).isEmpty();
    }

    // ac_0ef215d5 — GET returns the persisted row when one exists
    @Test
    void getSettings_withSeededRow_returnsSeededValues() {
        userSettingsService.seedDefaults(userA.getId());

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = getSettings(tokenA);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = resp.getBody();
        assertThat(body.get("currency_code")).isEqualTo("USD");
        assertThat(body.get("locale")).isEqualTo("en-US");
        assertThat(body.get("dark_mode")).isEqualTo(false);
        assertThat(userSettingsRepository.findById(userA.getId())).isPresent();
    }

    // ac_4ce75891 — PUT persists and response echoes saved values; ac_329569a7 round-trip
    @Test
    void putThenGet_persistsAndEchoes() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> putResp = putSettings(tokenA, settingsBody("EUR", "fr-FR", true));

        assertThat(putResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> putBody = putResp.getBody();
        assertThat(putBody).isNotNull();
        assertThat(putBody.get("currency_code")).isEqualTo("EUR");
        assertThat(putBody.get("locale")).isEqualTo("fr-FR");
        assertThat(putBody.get("dark_mode")).isEqualTo(true);

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> getResp = getSettings(tokenA);
        assertThat(getResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> getBody = getResp.getBody();
        assertThat(getBody.get("currency_code")).isEqualTo("EUR");
        assertThat(getBody.get("locale")).isEqualTo("fr-FR");
        assertThat(getBody.get("dark_mode")).isEqualTo(true);

        // Second PUT overwrites.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> putResp2 = putSettings(tokenA, settingsBody("JPY", "ja-JP", false));
        assertThat(putResp2.getStatusCode()).isEqualTo(HttpStatus.OK);

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> getResp2 = getSettings(tokenA);
        assertThat(getResp2.getBody().get("currency_code")).isEqualTo("JPY");
        assertThat(getResp2.getBody().get("locale")).isEqualTo("ja-JP");
        assertThat(getResp2.getBody().get("dark_mode")).isEqualTo(false);
    }

    // ac_e88b8b69 — invalid currency_code returns 400 with validation error referencing the field
    @Test
    void putWithInvalidCurrencyCode_returns400() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = putSettings(tokenA, settingsBody("US", "en-US", false));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("error")).isEqualTo("bad_request");
        // GlobalExceptionHandler encodes the offending field at the start of `message` as
        // "<fieldName>: <default message>". The JSON wire name is currency_code but the
        // Java property name (which validation errors expose) is currencyCode.
        assertThat(body.get("message").toString()).contains("currencyCode");

        // Additional: wrong case (lowercase) also fails the @Pattern.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp2 = putSettings(tokenA, settingsBody("usd", "en-US", false));
        assertThat(resp2.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp2.getBody().get("message").toString()).contains("currencyCode");

        // No row was persisted.
        assertThat(userSettingsRepository.findById(userA.getId())).isEmpty();
    }

    // ac_0950a52b — V4 migration creates user_settings with exactly the required columns/defaults
    @Test
    @SuppressWarnings("unchecked")
    void migration_v4_schemaMatchesSpec() {
        List<Map<String, Object>> cols = jdbc.queryForList(
                "select column_name, data_type, udt_name, is_nullable, column_default, character_maximum_length " +
                        "from information_schema.columns where table_name = 'user_settings' order by ordinal_position");

        assertThat(cols).hasSize(5);

        Map<String, Map<String, Object>> byName = new HashMap<>();
        for (Map<String, Object> row : cols) {
            byName.put(row.get("column_name").toString(), row);
        }

        // user_id uuid not null (PK + FK to users.id)
        Map<String, Object> userId = byName.get("user_id");
        assertThat(userId).isNotNull();
        assertThat(userId.get("udt_name").toString()).isEqualTo("uuid");
        assertThat(userId.get("is_nullable").toString()).isEqualTo("NO");

        // currency_code char(3) not null default 'USD'
        Map<String, Object> currency = byName.get("currency_code");
        assertThat(currency).isNotNull();
        assertThat(currency.get("udt_name").toString()).isEqualTo("bpchar");
        assertThat(((Number) currency.get("character_maximum_length")).intValue()).isEqualTo(3);
        assertThat(currency.get("is_nullable").toString()).isEqualTo("NO");
        assertThat(currency.get("column_default").toString()).contains("USD");

        // locale text not null default 'en-US'
        Map<String, Object> locale = byName.get("locale");
        assertThat(locale).isNotNull();
        assertThat(locale.get("udt_name").toString()).isEqualTo("text");
        assertThat(locale.get("is_nullable").toString()).isEqualTo("NO");
        assertThat(locale.get("column_default").toString()).contains("en-US");

        // dark_mode boolean not null default false
        Map<String, Object> darkMode = byName.get("dark_mode");
        assertThat(darkMode).isNotNull();
        assertThat(darkMode.get("udt_name").toString()).isEqualTo("bool");
        assertThat(darkMode.get("is_nullable").toString()).isEqualTo("NO");
        assertThat(darkMode.get("column_default").toString()).contains("false");

        // updated_at timestamptz not null default now()
        Map<String, Object> updatedAt = byName.get("updated_at");
        assertThat(updatedAt).isNotNull();
        assertThat(updatedAt.get("udt_name").toString()).isEqualTo("timestamptz");
        assertThat(updatedAt.get("is_nullable").toString()).isEqualTo("NO");
        assertThat(updatedAt.get("column_default").toString()).contains("now()");

        // PK is user_id
        List<Map<String, Object>> pkCols = jdbc.queryForList(
                "select kcu.column_name " +
                        "from information_schema.table_constraints tc " +
                        "join information_schema.key_column_usage kcu " +
                        "  on tc.constraint_name = kcu.constraint_name " +
                        " and tc.table_schema = kcu.table_schema " +
                        "where tc.table_name = 'user_settings' and tc.constraint_type = 'PRIMARY KEY'");
        assertThat(pkCols).hasSize(1);
        assertThat(pkCols.get(0).get("column_name").toString()).isEqualTo("user_id");

        // FK on user_id -> users(id) on delete cascade
        List<Map<String, Object>> fkInfo = jdbc.queryForList(
                "select rc.delete_rule " +
                        "from information_schema.referential_constraints rc " +
                        "join information_schema.table_constraints tc " +
                        "  on rc.constraint_name = tc.constraint_name " +
                        "where tc.table_name = 'user_settings' and tc.constraint_type = 'FOREIGN KEY'");
        assertThat(fkInfo).hasSize(1);
        assertThat(fkInfo.get(0).get("delete_rule").toString()).isEqualTo("CASCADE");
    }

    // ac_2dfebab5 — publishing UserRegisteredEvent seeds a defaults row for the new user
    @Test
    void userRegisteredEvent_seedsDefaults() {
        // Precondition: no row for userA yet.
        assertThat(userSettingsRepository.findById(userA.getId())).isEmpty();

        eventPublisher.publishEvent(new UserRegisteredEvent(userA.getId()));

        // The listener should have inserted a defaults row for userA.
        assertThat(userSettingsRepository.findById(userA.getId()))
                .as("UserRegisteredEvent must insert a user_settings row for the new user")
                .isPresent();

        // And GET returns the seeded defaults.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = getSettings(tokenA);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().get("currency_code")).isEqualTo("USD");
        assertThat(resp.getBody().get("locale")).isEqualTo("en-US");
        assertThat(resp.getBody().get("dark_mode")).isEqualTo(false);
    }

    // ac_329569a7 — settings are scoped to the caller (userA's row isn't visible to userB)
    @Test
    void settingsScopedToUser() {
        // userA persists non-default settings
        putSettings(tokenA, settingsBody("EUR", "fr-FR", true));

        // userB has no row — GET returns defaults, not userA's values
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> respB = getSettings(tokenB);
        assertThat(respB.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respB.getBody().get("currency_code")).isEqualTo("USD");
        assertThat(respB.getBody().get("locale")).isEqualTo("en-US");
        assertThat(respB.getBody().get("dark_mode")).isEqualTo(false);
        assertThat(userSettingsRepository.findById(userB.getId())).isEmpty();

        // userA still sees their persisted values
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> respA = getSettings(tokenA);
        assertThat(respA.getBody().get("currency_code")).isEqualTo("EUR");
    }
}
