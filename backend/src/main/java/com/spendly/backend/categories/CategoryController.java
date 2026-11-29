package com.spendly.backend.categories;

import com.spendly.backend.categories.dto.CategoryCreateRequest;
import com.spendly.backend.categories.dto.CategoryResponse;
import com.spendly.backend.categories.dto.CategoryUpdateRequest;
import com.spendly.backend.config.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<CategoryResponse> list(@CurrentUser UUID userId) {
        return service.list(userId);
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> create(@CurrentUser UUID userId,
                                                   @Valid @RequestBody CategoryCreateRequest req) {
        CategoryResponse created = service.create(userId, req);
        return ResponseEntity.created(URI.create("/api/v1/categories/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public CategoryResponse update(@CurrentUser UUID userId,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody CategoryUpdateRequest req) {
        return service.update(userId, id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUser UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
