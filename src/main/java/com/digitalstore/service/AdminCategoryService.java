
package com.digitalstore.service;

import com.digitalstore.dto.CategoryForm;
import com.digitalstore.entity.Category;
import com.digitalstore.repository.CategoryRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminCategoryService {

    private final CategoryRepository categoryRepository;

    public AdminCategoryService(
            CategoryRepository categoryRepository
    ) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<Category> getAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    /**
     * Количество товаров по категориям.
     * Один GROUP BY вместо запроса на каждую категорию.
     */
    @Transactional(readOnly = true)
    public Map<Long, Long> getProductCounts() {

        return categoryRepository.countProductsByCategory()
                .stream()
                .collect(Collectors.toMap(
                        CategoryRepository.CategoryProductCount::getCategoryId,
                        CategoryRepository.CategoryProductCount::getProductCount
                ));
    }

    @Transactional(readOnly = true)
    public Category getCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Категория не найдена"
                ));
    }

    @Transactional(readOnly = true)
    public CategoryForm getCategoryForm(Long id) {

        Category category = getCategory(id);

        CategoryForm form = new CategoryForm();
        form.setName(category.getName());
        form.setSlug(category.getSlug());

        return form;
    }

    @Transactional
    public void createCategory(CategoryForm form) {

        Category category = new Category();

        category.setName(form.getName().trim());
        category.setSlug(
                form.getSlug().trim().toLowerCase(Locale.ROOT)
        );

        categoryRepository.save(category);
    }

    @Transactional
    public void updateCategory(
            Long id,
            CategoryForm form
    ) {

        Category category = getCategory(id);

        category.setName(form.getName().trim());
        category.setSlug(
                form.getSlug().trim().toLowerCase(Locale.ROOT)
        );
    }
}
