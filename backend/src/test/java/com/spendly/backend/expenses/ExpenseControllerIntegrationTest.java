package com.spendly.backend.expenses;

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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ExpenseControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    private UserEntity userA;
    private UserEntity userB;
    private String tokenA;
    private String tokenB;
    private UUID categoryA1;
    private UUID categoryA2;
    private UUID categoryB1;

    @BeforeEach
    void setUp() {
        // Clean slate without dropping tables (Flyway already migrated).
        jdbc.execute("truncate table expenses, categories, users restart identity cascade");

        userA = userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), "a@example.com"));
        userB = userRepository.saveAndFlush(new UserEntity(UUID.randomUUID(), "b@example.com"));
        tokenA = jwtService.issue(userA.getId());
        tokenB = jwtService.issue(userB.getId());

        categoryA1 = postCategory(tokenA, "Groceries", "color.green.500");
        categoryA2 = postCategory(tokenA, "Transport", "color.blue.500");
        categoryB1 = postCategory(tokenB, "Rent", "color.red.500");
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    @SuppressWarnings("rawtypes")
    private UUID postCategory(String token, String name, String colorToken) {
        ResponseEntity<Map> resp = restTemplate.exchange(
                "/api/v1/categories",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("name", name, "color_token", colorToken), authHeaders(token)),
                Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(resp.getBody().get("id").toString());
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> getSummary(String token, String monthParam) {
        String url = monthParam == null
                ? "/api/v1/expenses"
                : "/api/v1/expenses?month=" + monthParam;
        return restTemplate.exchange(
                url,
                HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)),
                Map.class);
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> postExpense(String token, Map<String, Object> body) {
        return restTemplate.exchange(
                "/api/v1/expenses",
                HttpMethod.POST,
                new HttpEntity<>(body, authHeaders(token)),
                Map.class);
    }

    @SuppressWarnings("rawtypes")
    private ResponseEntity<Map> putExpense(String token, UUID id, Map<String, Object> body) {
        return restTemplate.exchange(
                "/api/v1/expenses/" + id,
                HttpMethod.PUT,
                new HttpEntity<>(body, authHeaders(token)),
                Map.class);
    }

    private ResponseEntity<Void> deleteExpense(String token, UUID id) {
        return restTemplate.exchange(
                "/api/v1/expenses/" + id,
                HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(token)),
                Void.class);
    }

    private ResponseEntity<Void> deleteCategory(String token, UUID id) {
        return restTemplate.exchange(
                "/api/v1/categories/" + id,
                HttpMethod.DELETE,
                new HttpEntity<>(authHeaders(token)),
                Void.class);
    }

    private Map<String, Object> expenseBody(UUID categoryId, long minorUnits, String currency, String occurredOn, String note) {
        Map<String, Object> body = new HashMap<>();
        body.put("category_id", categoryId.toString());
        body.put("minor_units", minorUnits);
        body.put("currency_code", currency);
        body.put("occurred_on", occurredOn);
        if (note != null) {
            body.put("note", note);
        }
        return body;
    }

    // ac_71539968
    @Test
    void getExpenses_returnsOnlyCallersExpenses() {
        // Two rows for userA + one for userB, all in 2026-06
        postExpense(tokenA, expenseBody(categoryA1, 1500L, "USD", "2026-06-05", "milk"));
        postExpense(tokenA, expenseBody(categoryA2, 2500L, "USD", "2026-06-10", "bus"));
        postExpense(tokenB, expenseBody(categoryB1, 9000L, "USD", "2026-06-01", "rent"));

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> summaryA = getSummary(tokenA, "2026-06");
        assertThat(summaryA.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> bodyA = summaryA.getBody();
        assertThat(bodyA).containsKeys("items", "total_minor_units", "per_category");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) bodyA.get("items");
        assertThat(items).hasSize(2);
        // Shape of a row
        assertThat(items.get(0))
                .containsKeys("id", "category_id", "minor_units", "currency_code", "occurred_on", "note", "created_at");
        assertThat(((Number) bodyA.get("total_minor_units")).longValue()).isEqualTo(4000L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> perCat = (List<Map<String, Object>>) bodyA.get("per_category");
        assertThat(perCat).hasSize(2);
        Map<UUID, Long> perCatMap = new HashMap<>();
        for (Map<String, Object> row : perCat) {
            perCatMap.put(UUID.fromString(row.get("category_id").toString()),
                    ((Number) row.get("minor_units")).longValue());
        }
        assertThat(perCatMap.get(categoryA1)).isEqualTo(1500L);
        assertThat(perCatMap.get(categoryA2)).isEqualTo(2500L);

        // User scoping on GET — userB must not see any of userA's rows.
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> summaryB = getSummary(tokenB, "2026-06");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsB = (List<Map<String, Object>>) summaryB.getBody().get("items");
        assertThat(itemsB).hasSize(1);
        assertThat(((Number) summaryB.getBody().get("total_minor_units")).longValue()).isEqualTo(9000L);
    }

    // ac_1033297e
    @Test
    void postThenGet_createsAndShiftsTotals() {
        postExpense(tokenA, expenseBody(categoryA1, 1000L, "USD", "2026-07-02", "coffee"));

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> before = getSummary(tokenA, "2026-07");
        long totalBefore = ((Number) before.getBody().get("total_minor_units")).longValue();
        @SuppressWarnings("unchecked")
        int countBefore = ((List<Map<String, Object>>) before.getBody().get("items")).size();

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = postExpense(tokenA,
                expenseBody(categoryA1, 2500L, "USD", "2026-07-15", "fancy coffee"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        assertThat(((Number) created.getBody().get("minor_units")).longValue()).isEqualTo(2500L);
        assertThat(created.getBody().get("currency_code")).isEqualTo("USD");
        assertThat(created.getBody().get("occurred_on")).isEqualTo("2026-07-15");
        assertThat(created.getBody().get("note")).isEqualTo("fancy coffee");
        assertThat(created.getBody().get("created_at")).as("POST response must include created_at").isNotNull();
        UUID newId = UUID.fromString(created.getBody().get("id").toString());

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> after = getSummary(tokenA, "2026-07");
        assertThat(((Number) after.getBody().get("total_minor_units")).longValue()).isEqualTo(totalBefore + 2500L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsAfter = (List<Map<String, Object>>) after.getBody().get("items");
        assertThat(itemsAfter).hasSize(countBefore + 1);
        assertThat(itemsAfter)
                .extracting(row -> row.get("id").toString())
                .contains(newId.toString());

        // per_category for categoryA1 should reflect both rows
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> perCat = (List<Map<String, Object>>) after.getBody().get("per_category");
        long categoryA1Total = perCat.stream()
                .filter(row -> row.get("category_id").toString().equals(categoryA1.toString()))
                .mapToLong(row -> ((Number) row.get("minor_units")).longValue())
                .sum();
        assertThat(categoryA1Total).isEqualTo(1000L + 2500L);
    }

    // ac_073defa9 — ownership is non-enumerable → 404, never 403
    @Test
    void putOtherUsersExpense_returns404() {
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> created = postExpense(tokenA,
                expenseBody(categoryA1, 1200L, "USD", "2026-07-20", "lunch"));
        UUID aId = UUID.fromString(created.getBody().get("id").toString());

        // userB tries to update userA's expense (even referencing userB's own category)
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = putExpense(tokenB, aId,
                expenseBody(categoryB1, 9999L, "USD", "2026-07-21", "hijack"));

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ac_e33bbb77
    @Test
    void deleteThenGet_removesAndShiftsTotals() {
        postExpense(tokenA, expenseBody(categoryA1, 1000L, "USD", "2026-08-01", null));
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> doomed = postExpense(tokenA,
                expenseBody(categoryA1, 4200L, "USD", "2026-08-10", "to be removed"));
        UUID id = UUID.fromString(doomed.getBody().get("id").toString());

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> before = getSummary(tokenA, "2026-08");
        long totalBefore = ((Number) before.getBody().get("total_minor_units")).longValue();
        assertThat(totalBefore).isEqualTo(5200L);

        ResponseEntity<Void> del = deleteExpense(tokenA, id);
        assertThat(del.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> after = getSummary(tokenA, "2026-08");
        assertThat(((Number) after.getBody().get("total_minor_units")).longValue()).isEqualTo(1000L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsAfter = (List<Map<String, Object>>) after.getBody().get("items");
        assertThat(itemsAfter)
                .extracting(row -> row.get("id").toString())
                .doesNotContain(id.toString());
    }

    // Additional coverage for ac_71539968 — month boundaries + user scoping
    @Test
    void monthFilter_includesOnlyRequestedMonth() {
        postExpense(tokenA, expenseBody(categoryA1, 100L, "USD", "2026-01-31", "jan last"));
        postExpense(tokenA, expenseBody(categoryA1, 200L, "USD", "2026-02-01", "feb first"));
        postExpense(tokenA, expenseBody(categoryA1, 300L, "USD", "2026-02-28", "feb last"));
        postExpense(tokenA, expenseBody(categoryA1, 400L, "USD", "2026-03-01", "mar first"));

        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> febSummary = getSummary(tokenA, "2026-02");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) febSummary.getBody().get("items");
        assertThat(items).hasSize(2);
        assertThat(((Number) febSummary.getBody().get("total_minor_units")).longValue()).isEqualTo(500L);
        assertThat(items).extracting(row -> row.get("occurred_on").toString())
                .containsExactlyInAnyOrder("2026-02-01", "2026-02-28");
    }

    // Cross-user categoryId guard for ac_073defa9
    @Test
    void postWithOtherUsersCategoryId_returns404() {
        // userA tries to post an expense referencing userB's category_id
        @SuppressWarnings("rawtypes")
        ResponseEntity<Map> resp = postExpense(tokenA,
                expenseBody(categoryB1, 1000L, "USD", "2026-07-05", "sneak"));
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // Optional 7th — exercises the `on delete restrict` FK via the categories endpoint.
    // DataIntegrityViolationException is already mapped to 409 in GlobalExceptionHandler.
    @Test
    void deleteCategoryWithExpenses_returns409() {
        postExpense(tokenA, expenseBody(categoryA1, 1500L, "USD", "2026-09-05", "has fk"));

        ResponseEntity<Void> del = deleteCategory(tokenA, categoryA1);
        assertThat(del.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}
