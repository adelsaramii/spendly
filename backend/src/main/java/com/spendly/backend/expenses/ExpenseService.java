package com.spendly.backend.expenses;

import com.spendly.backend.categories.CategoryRepository;
import com.spendly.backend.common.NotFoundException;
import com.spendly.backend.expenses.dto.ExpenseCreateRequest;
import com.spendly.backend.expenses.dto.ExpenseResponse;
import com.spendly.backend.expenses.dto.ExpenseUpdateRequest;
import com.spendly.backend.expenses.dto.MonthlySummaryResponse;
import com.spendly.backend.expenses.dto.PerCategoryTotal;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class ExpenseService {

    private final ExpenseRepository repository;
    private final CategoryRepository categoryRepository;
    private final EntityManager entityManager;

    public ExpenseService(ExpenseRepository repository,
                          CategoryRepository categoryRepository,
                          EntityManager entityManager) {
        this.repository = repository;
        this.categoryRepository = categoryRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public MonthlySummaryResponse monthlySummary(UUID userId, YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        List<ExpenseResponse> items = repository
                .findAllByUserIdAndOccurredOnBetweenOrderByOccurredOnDescCreatedAtDesc(userId, from, to)
                .stream()
                .map(ExpenseResponse::from)
                .toList();

        long total = items.stream().mapToLong(ExpenseResponse::minorUnits).sum();

        Map<UUID, Long> grouped = items.stream()
                .collect(Collectors.groupingBy(
                        ExpenseResponse::categoryId,
                        Collectors.summingLong(ExpenseResponse::minorUnits)));

        List<PerCategoryTotal> perCategory = grouped.entrySet().stream()
                .map(e -> new PerCategoryTotal(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(PerCategoryTotal::categoryId))
                .toList();

        return new MonthlySummaryResponse(items, total, perCategory);
    }

    public ExpenseResponse create(UUID userId, ExpenseCreateRequest req) {
        // Cross-user category ids must be non-enumerable → 404, not 403.
        categoryRepository.findByIdAndUserId(req.categoryId(), userId)
                .orElseThrow(() -> new NotFoundException("category not found"));

        ExpenseEntity saved = repository.saveAndFlush(new ExpenseEntity(
                UUID.randomUUID(),
                userId,
                req.categoryId(),
                req.minorUnits(),
                req.currencyCode(),
                req.occurredOn(),
                req.note()));
        // Refresh so the DB-generated created_at is populated on the entity we return.
        entityManager.refresh(saved);
        return ExpenseResponse.from(saved);
    }

    public ExpenseResponse update(UUID userId, UUID id, ExpenseUpdateRequest req) {
        ExpenseEntity existing = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("expense not found"));

        // Cross-user category ids must be non-enumerable → 404, not 403.
        categoryRepository.findByIdAndUserId(req.categoryId(), userId)
                .orElseThrow(() -> new NotFoundException("category not found"));

        existing.setCategoryId(req.categoryId());
        existing.setMinorUnits(req.minorUnits());
        existing.setCurrencyCode(req.currencyCode());
        existing.setOccurredOn(req.occurredOn());
        existing.setNote(req.note());
        return ExpenseResponse.from(repository.saveAndFlush(existing));
    }

    public void delete(UUID userId, UUID id) {
        long removed = repository.deleteByIdAndUserId(id, userId);
        if (removed == 0) {
            throw new NotFoundException("expense not found");
        }
    }
}
