package com.spendly.backend.categories;

import com.spendly.backend.categories.dto.CategoryCreateRequest;
import com.spendly.backend.categories.dto.CategoryResponse;
import com.spendly.backend.categories.dto.CategoryUpdateRequest;
import com.spendly.backend.common.NotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class CategoryService {

    private final CategoryRepository repository;
    private final EntityManager entityManager;

    public CategoryService(CategoryRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(UUID userId) {
        return repository.findAllByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    public CategoryResponse create(UUID userId, CategoryCreateRequest req) {
        CategoryEntity saved = repository.saveAndFlush(
                new CategoryEntity(UUID.randomUUID(), userId, req.name(), req.colorToken()));
        // Refresh so the DB-generated created_at is populated on the entity we return.
        entityManager.refresh(saved);
        return CategoryResponse.from(saved);
    }

    public CategoryResponse update(UUID userId, UUID id, CategoryUpdateRequest req) {
        CategoryEntity existing = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("category not found"));
        existing.setName(req.name());
        existing.setColorToken(req.colorToken());
        return CategoryResponse.from(repository.saveAndFlush(existing));
    }

    public void delete(UUID userId, UUID id) {
        long removed = repository.deleteByIdAndUserId(id, userId);
        if (removed == 0) {
            throw new NotFoundException("category not found");
        }
    }
}
