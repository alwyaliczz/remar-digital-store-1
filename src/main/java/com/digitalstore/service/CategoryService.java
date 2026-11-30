
package com.digitalstore.service;

import com.digitalstore.entity.Category;
import com.digitalstore.repository.CategoryRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(
            CategoryRepository categoryRepository
    ) {
        this.categoryRepository = categoryRepository;
    }

    // Все категории
    public List<Category> getAllCategories() {
        return categoryRepository.findAll();
    }

    // Получение категории по slug
    public Category getCategoryBySlug(String slug) {

        return categoryRepository.findBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Категория не найдена"
                ));
    }
}
