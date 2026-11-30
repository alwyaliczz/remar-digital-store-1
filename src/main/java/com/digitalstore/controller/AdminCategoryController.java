
package com.digitalstore.controller;

import com.digitalstore.dto.CategoryForm;
import com.digitalstore.entity.Category;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.service.AdminCategoryService;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Controller
@RequestMapping("/admin/categories")
public class AdminCategoryController {

    private final AdminCategoryService categoryService;
    private final CategoryRepository categoryRepository;

    public AdminCategoryController(
            AdminCategoryService categoryService,
            CategoryRepository categoryRepository
    ) {
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
    }

    // Список категорий
    @GetMapping
    public String list(Model model) {

        List<Category> categories =
                categoryService.getAllCategories();

        // Количество товаров по категориям одним запросом
        Map<Long, Long> productCounts =
                categoryService.getProductCounts();

        model.addAttribute("categories", categories);
        model.addAttribute("productCounts", productCounts);

        return "admin/categories";
    }

    // Форма создания
    @GetMapping("/new")
    public String newCategory(Model model) {

        model.addAttribute("categoryForm", new CategoryForm());

        return "admin/category-form";
    }

    // Создание
    @PostMapping
    public String create(
            @Valid @ModelAttribute("categoryForm")
            CategoryForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {

        validateUnique(form, null, bindingResult);

        if (bindingResult.hasErrors()) {
            return "admin/category-form";
        }

        categoryService.createCategory(form);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Категория успешно создана"
        );

        return "redirect:/admin/categories";
    }

    // Форма редактирования
    @GetMapping("/{id}/edit")
    public String edit(
            @PathVariable Long id,
            Model model
    ) {

        model.addAttribute(
                "categoryForm",
                categoryService.getCategoryForm(id)
        );

        model.addAttribute("categoryId", id);

        // Сколько товаров привязано к категории:
        // подсказываем администратору перед сменой slug.

        model.addAttribute(
                "productCount",
                categoryService.getProductCounts()
                        .getOrDefault(id, 0L)
        );

        return "admin/category-form";
    }

    // Сохранение изменений
    @PostMapping("/{id}")
    public String update(
            @PathVariable Long id,
            @Valid @ModelAttribute("categoryForm")
            CategoryForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        categoryService.getCategory(id);

        validateUnique(form, id, bindingResult);

        if (bindingResult.hasErrors()) {
            model.addAttribute("categoryId", id);
            model.addAttribute(
                    "productCount",
                    categoryService.getProductCounts().getOrDefault(id, 0L)
            );
            return "admin/category-form";
        }

        categoryService.updateCategory(id, form);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Категория успешно обновлена"
        );

        return "redirect:/admin/categories";
    }

    // Проверка уникальности
    private void validateUnique(
            CategoryForm form,
            Long currentId,
            BindingResult bindingResult
    ) {

        if (form.getName() != null
                && !form.getName().isBlank()) {

            String name = form.getName().trim();

            // Проверка уникальности выполняется запросом,
            // а не перебором всех категорий в памяти.

            boolean duplicate = currentId == null
                    ? categoryRepository.existsByNameIgnoreCase(name)
                    : categoryRepository
                            .existsByNameIgnoreCaseAndIdNot(name, currentId);

            if (duplicate) {
                bindingResult.rejectValue(
                        "name",
                        "duplicate",
                        "Категория с таким названием уже существует"
                );
            }
        }

        if (form.getSlug() != null
                && !form.getSlug().isBlank()) {

            String slug = form.getSlug()
                    .trim()
                    .toLowerCase(Locale.ROOT);

            categoryRepository.findBySlug(slug)
                    .filter(category ->
                            !category.getId().equals(currentId)
                    )
                    .ifPresent(category ->
                            bindingResult.rejectValue(
                                    "slug",
                                    "duplicate",
                                    "Категория с таким slug уже существует"
                            )
                    );
        }
    }
}
