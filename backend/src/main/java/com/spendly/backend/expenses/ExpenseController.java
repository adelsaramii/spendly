package com.spendly.backend.expenses;

import com.spendly.backend.config.CurrentUser;
import com.spendly.backend.expenses.dto.ExpenseCreateRequest;
import com.spendly.backend.expenses.dto.ExpenseResponse;
import com.spendly.backend.expenses.dto.ExpenseUpdateRequest;
import com.spendly.backend.expenses.dto.MonthlySummaryResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/expenses")
public class ExpenseController {

    private final ExpenseService service;

    public ExpenseController(ExpenseService service) {
        this.service = service;
    }

    @GetMapping
    public MonthlySummaryResponse list(@CurrentUser UUID userId,
                                       @RequestParam(value = "month", required = false) String monthStr) {
        YearMonth month;
        if (monthStr == null || monthStr.isBlank()) {
            month = YearMonth.now(ZoneOffset.UTC);
        } else {
            try {
                month = YearMonth.parse(monthStr);
            } catch (DateTimeParseException ex) {
                throw new BadMonthException("month must be in YYYY-MM format");
            }
        }
        return service.monthlySummary(userId, month);
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> create(@CurrentUser UUID userId,
                                                  @Valid @RequestBody ExpenseCreateRequest req) {
        ExpenseResponse created = service.create(userId, req);
        return ResponseEntity.created(URI.create("/api/v1/expenses/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public ExpenseResponse update(@CurrentUser UUID userId,
                                  @PathVariable UUID id,
                                  @Valid @RequestBody ExpenseUpdateRequest req) {
        return service.update(userId, id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUser UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @ExceptionHandler(BadMonthException.class)
    public ResponseEntity<Map<String, Object>> handleBadMonth(BadMonthException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "error", "bad_request",
                "message", ex.getMessage()
        ));
    }

    /** Local sentinel for invalid month query params. */
    static class BadMonthException extends RuntimeException {
        BadMonthException(String msg) {
            super(msg);
        }
    }
}
