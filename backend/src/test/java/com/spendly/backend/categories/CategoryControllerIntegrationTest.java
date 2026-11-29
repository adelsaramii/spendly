package com.spendly.backend.categories;

import com.spendly.backend.config.JwtService;
import com.spendly.backend.users.UserEntity;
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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CategoryControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    private UserEntity userA;
    private UserEntity userB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        // Clean slate without dropping tables (Flyway already migrated).
        jdbc.execute("truncate table categories, users restart identity cascade");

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
    private ResponseEntity<java.util.List> getList(String token) {
        return restTemplate.exchange(
                "/api/v1/categories",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)),
                java.util.List.class);
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> post(String token, Map<String, Object> body) {
        return restTemplate.exchange(
                "/api/v1/categories",
                HttpMethod.POST,
                new HttpEntity<>(body, authHeaders(token)),
                Map.class);
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> put(String token, UUID id, Map<String, Object> body) {
        return restTemplate.exchange(
                "/api/v1/categories/" + id,
                HttpMethod.PUT,
                new HttpEntity<>(body, authHeaders(token)),
                Map.class);
    }

    private ResponseEntity<Void> delete(String token, UUID id) {
        return restTemplate.exchange(
                "/api/v1/categories/" + id,
                HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(token)),
                Void.class);
    }

    // ac_85074dbe
    @Test
    void getCategories_returnsOnlyCallersCategories() {
        post(tokenA, Map.of("name", "Groceries", "color_token", "color.green.500"));
        post(tokenA, Map.of("name", "Transport", "color_token", "color.blue.500"));
        post(tokenB, Map.of("name", "Rent", "color_token", "color.red.500"));

        @SuppressWarnings("rawtypes")
        ResponseEntity<java.util.List> listA = getList(tokenA);
        assertThat(listA.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listA.getBody()).hasSize(2);

        @SuppressWarnings("rawtypes")
        ResponseEntity<java.util.List> listB = getList(tokenB);
        assertThat(listB.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listB.getBody()).hasSize(1);

        // Shape of a row
        @SuppressWarnings("unchecked")
        Map<String, Object> firstA = (Map<String, Object>) listA.getBody().get(0);
        assertThat(firstA).containsKeys("id", "name", "color_token", "created_at");
    }

    // ac_915ffc8a
    @Test
    void postThenGet_createsAndLists() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = post(tokenA, Map.of("name", "Dining", "color_token", "color.amber.500"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        assertThat(created.getBody().get("name")).isEqualTo("Dining");
        assertThat(created.getBody().get("color_token")).isEqualTo("color.amber.500");
        assertThat(created.getBody().get("created_at")).as("POST response must include created_at").isNotNull();
        UUID newId = UUID.fromString(created.getBody().get("id").toString());

        @SuppressWarnings("rawtypes")
        ResponseEntity<java.util.List> list = getList(tokenA);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody())
                .extracting(row -> ((Map<?, ?>) row).get("id").toString())
                .contains(newId.toString());
    }

    // ac_d89ca3c7 — ownership is non-enumerable → 404, never 403
    @Test
    void putOtherUsersCategory_returns404() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = post(tokenA, Map.of("name", "Secret", "color_token", "color.purple.500"));
        UUID aId = UUID.fromString(created.getBody().get("id").toString());

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = put(tokenB, aId, Map.of("name", "Hijack", "color_token", "color.red.500"));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ac_933b858b
    @Test
    void deleteThenGet_removesRow() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = post(tokenA, Map.of("name", "Hobbies", "color_token", "color.pink.500"));
        UUID id = UUID.fromString(created.getBody().get("id").toString());

        ResponseEntity<Void> del = delete(tokenA, id);
        assertThat(del.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        @SuppressWarnings("rawtypes")
        ResponseEntity<java.util.List> list = getList(tokenA);
        assertThat(list.getBody())
                .extracting(row -> ((Map<?, ?>) row).get("id").toString())
                .doesNotContain(id.toString());
    }

    // end-to-end update (part of ac_80786ac7)
    @Test
    void createThenUpdate_persistsNewName() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = post(tokenA, Map.of("name", "Old", "color_token", "color.gray.500"));
        UUID id = UUID.fromString(created.getBody().get("id").toString());

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> updated = put(tokenA, id, Map.of("name", "New", "color_token", "color.teal.500"));
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updated.getBody().get("name")).isEqualTo("New");
        assertThat(updated.getBody().get("color_token")).isEqualTo("color.teal.500");

        @SuppressWarnings("rawtypes")
        ResponseEntity<java.util.List> list = getList(tokenA);
        @SuppressWarnings("unchecked")
        Map<String, Object> row = (Map<String, Object>) list.getBody().stream()
                .filter(r -> ((Map<?, ?>) r).get("id").toString().equals(id.toString()))
                .findFirst()
                .orElseThrow();
        assertThat(row.get("name")).isEqualTo("New");
    }

    // ac_36548e74 — case-insensitive uniqueness on (user_id, lower(name))
    @Test
    void uniqueNameConstraint_isCaseInsensitive() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> first = post(tokenA, Map.of("name", "Housing", "color_token", "color.slate.500"));
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> dup = post(tokenA, Map.of("name", "HOUSING", "color_token", "color.slate.600"));
        assertThat(dup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}
