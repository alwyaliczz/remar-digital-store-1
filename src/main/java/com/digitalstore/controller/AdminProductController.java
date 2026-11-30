
package com.digitalstore.controller;

import com.digitalstore.dto.ProductForm;
import com.digitalstore.entity.Product;
import com.digitalstore.service.AdminProductService;
import com.digitalstore.service.AdminProductVariantService;
import com.digitalstore.service.ProductImageService;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;

@Controller
@RequestMapping("/admin/products")
public class AdminProductController {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final AdminProductService adminProductService;
    private final ProductImageService productImageService;
    private final AdminProductVariantService variantService;

    public AdminProductController(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            AdminProductService adminProductService,
            ProductImageService productImageService,
            AdminProductVariantService variantService
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.adminProductService = adminProductService;
        this.productImageService = productImageService;
        this.variantService = variantService;
    }

    // ==========================================
    // СПИСОК ТОВАРОВ
    // ==========================================

    @GetMapping
    public String productList(Model model) {

        model.addAttribute(
                "products",
                productRepository.findAll()
        );

        return "admin/products";
    }

    // ==========================================
    // СОЗДАНИЕ ТОВАРА
    // ==========================================

    @GetMapping("/new")
    public String newProduct(Model model) {

        model.addAttribute(
                "productForm",
                new ProductForm()
        );

        model.addAttribute(
                "categories",
                categoryRepository.findAll()
        );

        return "admin/product-form";
    }

    @PostMapping
    public String createProduct(
            @Valid @ModelAttribute("productForm") ProductForm form,
            BindingResult bindingResult,
            Model model
    ) {

        if (form.getSlug() != null
                && productRepository.existsBySlug(form.getSlug())) {

            bindingResult.rejectValue(
                    "slug",
                    "duplicate",
                    "Товар с таким slug уже существует"
            );
        }

        if (bindingResult.hasErrors()) {

            model.addAttribute(
                    "categories",
                    categoryRepository.findAll()
            );

            return "admin/product-form";
        }

        adminProductService.createProduct(form);

        return "redirect:/admin/products";
    }

    // ==========================================
    // РЕДАКТОР ТОВАРА
    // ==========================================

    @GetMapping("/{id}/edit")
    public String editProduct(
            @PathVariable Long id,
            Model model
    ) {

        Product product = getProduct(id);

        model.addAttribute(
                "productForm",
                adminProductService.getProductForm(id)
        );

        addEditorAttributes(model, product);

        return "admin/product-form";
    }

    // ==========================================
    // СОХРАНЕНИЕ ТОВАРА
    // ==========================================

    @PostMapping("/{id}")
    public String updateProduct(
            @PathVariable Long id,
            @Valid @ModelAttribute("productForm") ProductForm form,
            BindingResult bindingResult,
            @RequestParam(value = "image", required = false)
            MultipartFile image,
            Model model,
            RedirectAttributes redirectAttributes
    ) throws IOException {

        Product product = getProduct(id);

        if (form.getSlug() != null) {

            productRepository.findBySlug(form.getSlug())
                    .filter(existing ->
                            !existing.getId().equals(id)
                    )
                    .ifPresent(existing ->
                            bindingResult.rejectValue(
                                    "slug",
                                    "duplicate",
                                    "Товар с таким slug уже существует"
                            )
                    );
        }

        if (bindingResult.hasErrors()) {

            addEditorAttributes(model, product);

            return "admin/product-form";
        }

        String imageUrl = null;

        if (image != null && !image.isEmpty()) {
            imageUrl = productImageService.save(image);
        }

        adminProductService.updateProduct(
                id,
                form,
                imageUrl
        );

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Товар успешно обновлён"
        );

        return "redirect:/admin/products/" + id + "/edit";
    }

    // ==========================================
    // ПУБЛИКАЦИЯ ТОВАРА
    // ==========================================

    @PostMapping("/{id}/publish")
    public String publishProduct(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        try {

            adminProductService.publishProduct(id);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Товар опубликован и доступен для покупки"
            );

        } catch (IllegalStateException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );
        }

        return "redirect:/admin/products/" + id + "/edit";
    }

    // ==========================================
    // СНЯТИЕ ТОВАРА С ПУБЛИКАЦИИ
    // ==========================================

    @PostMapping("/{id}/unpublish")
    public String unpublishProduct(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        adminProductService.unpublishProduct(id);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Товар снят с публикации и недоступен для покупки"
        );

        return "redirect:/admin/products/" + id + "/edit";
    }

    // ==========================================
    // ДАННЫЕ КОНСТРУКТОРА
    // ==========================================

    private void addEditorAttributes(
            Model model,
            Product product
    ) {

        model.addAttribute(
                "productId",
                product.getId()
        );

        model.addAttribute(
                "categories",
                categoryRepository.findAll()
        );

        model.addAttribute(
                "currentImageUrl",
                product.getImageUrl()
        );

        model.addAttribute("product", product);

        model.addAttribute(
                "variants",
                variantService.getVariants(product.getId())
        );
    }

    // ==========================================
    // ПОИСК ТОВАРА
    // ==========================================

    private Product getProduct(Long id) {

        return productRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Товар не найден"
                        )
                );
    }
}
