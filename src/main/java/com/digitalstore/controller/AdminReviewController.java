package com.digitalstore.controller;

import com.digitalstore.dto.AdminReviewForm;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.service.ProductReviewService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/reviews")
public class AdminReviewController {

    private static final String PAGE = "admin/reviews";
    private static final String FORM_PAGE = "admin/review-form";

    private final ProductReviewService reviewService;

    public AdminReviewController(
            ProductReviewService reviewService
    ) {
        this.reviewService = reviewService;
    }

    // ==========================================
    // СПИСОК ОТЗЫВОВ
    // ==========================================

    @GetMapping
    public String list(
            @RequestParam(
                    name = "productId",
                    required = false
            ) Long productId,
            @RequestParam(
                    name = "status",
                    defaultValue = ""
            ) String status,
            @RequestParam(
                    name = "page",
                    defaultValue = "0"
            ) int page,
            Model model
    ) {

        Boolean published = parsePublished(status);

        Page<ProductReview> reviews = reviewService.getAdminReviews(
                productId,
                published,
                page
        );

        model.addAttribute("reviews", reviews);
        model.addAttribute("totalReviews", reviews.getTotalElements());
        model.addAttribute("products", reviewService.getReviewProducts());
        model.addAttribute("selectedProductId", productId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute(
                "isFiltered",
                productId != null || published != null
        );
        model.addAttribute("currentPage", reviews.getNumber());
        model.addAttribute("totalPages", reviews.getTotalPages());
        model.addAttribute("publishedCount", reviewService.countPublished());
        model.addAttribute("draftCount", reviewService.countDrafts());

        return PAGE;
    }

    // ==========================================
    // СОЗДАНИЕ ОТЗЫВА
    // ==========================================

    @GetMapping("/new")
    public String newReview(
            @RequestParam(
                    name = "productId",
                    required = false
            ) Long productId,
            Model model
    ) {

        model.addAttribute("products", reviewService.getReviewProducts());

        if (productId != null) {
            addEditorData(model, productId, null, null, null);
        }

        return FORM_PAGE;
    }

    @PostMapping
    public String create(
            @Valid @ModelAttribute("reviewForm")
            AdminReviewForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        Product product = addEditorData(
                model,
                form.getProductId(),
                null,
                null,
                form
        );

        if (bindingResult.hasErrors() || product == null) {

            model.addAttribute("products", reviewService.getReviewProducts());

            if (product == null) {
                model.addAttribute(
                        "errorMessage",
                        "Выберите товар"
                );
            }

            return FORM_PAGE;
        }

        try {

            reviewService.createAdminReview(form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Отзыв создан"
        );

        addListParameters(
                redirectAttributes,
                form.getProductId(),
                Boolean.TRUE.equals(form.getPublished())
                        ? ""
                        : "draft"
        );

        return "redirect:/admin/reviews";
    }

    // ==========================================
    // РЕДАКТИРОВАНИЕ ОТЗЫВА
    // ==========================================

    @GetMapping("/{id}/edit")
    public String edit(
            @PathVariable Long id,
            Model model
    ) {

        ProductReview review = reviewService.getAdminReview(id);

        addEditorData(
                model,
                review.getProduct().getId(),
                id,
                review,
                null
        );

        return FORM_PAGE;
    }

    @PostMapping("/{id}")
    public String update(
            @PathVariable Long id,
            @Valid @ModelAttribute("reviewForm")
            AdminReviewForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        ProductReview review = reviewService.getAdminReview(id);

        addEditorData(
                model,
                review.getProduct().getId(),
                id,
                review,
                form
        );

        if (bindingResult.hasErrors()) {
            return FORM_PAGE;
        }

        try {

            reviewService.updateAdminReview(id, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Отзыв обновлён"
        );

        addListParameters(
                redirectAttributes,
                review.getProduct().getId(),
                Boolean.TRUE.equals(form.getPublished())
                        ? ""
                        : "draft"
        );

        return "redirect:/admin/reviews";
    }

    // ==========================================
    // ПУБЛИКАЦИЯ И УДАЛЕНИЕ
    // ==========================================

    @PostMapping("/{id}/publish")
    public String publish(
            @PathVariable Long id,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "") String status,
            RedirectAttributes redirectAttributes
    ) {

        reviewService.setPublished(id, true);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Отзыв опубликован"
        );

        addListParameters(redirectAttributes, productId, status);

        return "redirect:/admin/reviews";
    }

    @PostMapping("/{id}/unpublish")
    public String unpublish(
            @PathVariable Long id,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "") String status,
            RedirectAttributes redirectAttributes
    ) {

        reviewService.setPublished(id, false);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Отзыв снят с публикации"
        );

        addListParameters(redirectAttributes, productId, status);

        return "redirect:/admin/reviews";
    }

    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "") String status,
            RedirectAttributes redirectAttributes
    ) {

        reviewService.deleteReview(id);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Отзыв удалён"
        );

        addListParameters(redirectAttributes, productId, status);

        return "redirect:/admin/reviews";
    }

    // ==========================================
    // МАССОВАЯ ГЕНЕРАЦИЯ
    // ==========================================

    @PostMapping("/generate")
    public String generate(
            @RequestParam Long productId,
            @RequestParam(defaultValue = "5") int count,
            RedirectAttributes redirectAttributes
    ) {

        try {

            int created = reviewService.generateDrafts(
                    productId,
                    count
            );

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Создано черновиков: " + created
                            + ". Проверьте тексты и опубликуйте их."
            );

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );
        }

        redirectAttributes.addAttribute("productId", productId);
        redirectAttributes.addAttribute("status", "draft");

        return "redirect:/admin/reviews";
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private Product addEditorData(
            Model model,
            Long productId,
            Long reviewId,
            ProductReview review,
            AdminReviewForm submittedForm
    ) {

        if (productId == null) {
            return null;
        }

        Product product;

        try {

            product = reviewService.getProductForReview(productId);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            return null;
        }

        model.addAttribute("product", product);
        model.addAttribute("reviewId", reviewId);
        model.addAttribute("review", review);
        model.addAttribute("products", reviewService.getReviewProducts());

        AdminReviewForm form = submittedForm;

        if (form == null) {

            form = review != null
                    ? reviewService.getAdminReviewForm(review)
                    : reviewService.newAdminReviewForm(productId);
        }

        model.addAttribute("reviewForm", form);

        model.addAttribute(
                "variantNames",
                reviewService.getVariantNames(
                        productId,
                        form.getVariantName()
                )
        );

        return product;
    }

    private static Boolean parsePublished(String status) {

        if ("published".equals(status)) {
            return true;
        }

        if ("draft".equals(status)) {
            return false;
        }

        return null;
    }

    private static void addListParameters(
            RedirectAttributes redirectAttributes,
            Long productId,
            String status
    ) {

        if (productId != null) {
            redirectAttributes.addAttribute("productId", productId);
        }

        if (status != null && !status.isBlank()) {
            redirectAttributes.addAttribute("status", status);
        }
    }
}