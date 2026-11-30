
package com.digitalstore.controller;

import com.digitalstore.dto.ProductVariantForm;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.service.AdminProductVariantService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/products/{productId}/variants")
public class AdminProductVariantController {

    private final AdminProductVariantService variantService;
    private final ProductRepository productRepository;

    public AdminProductVariantController(
            AdminProductVariantService variantService,
            ProductRepository productRepository
    ) {
        this.variantService = variantService;
        this.productRepository = productRepository;
    }

    // Список тарифов товара
    @GetMapping
    public String list(
            @PathVariable Long productId,
            Model model
    ) {
        addProduct(model, productId);

        model.addAttribute(
                "variants",
                variantService.getVariants(productId)
        );

        return "admin/product-variants";
    }

    // Форма создания тарифа
    @GetMapping("/new")
    public String newVariant(
            @PathVariable Long productId,
            Model model
    ) {
        addProduct(model, productId);

        model.addAttribute(
                "variantForm",
                new ProductVariantForm()
        );

        return "admin/product-variant-form";
    }

    // Создание тарифа
    @PostMapping
    public String create(
            @PathVariable Long productId,
            @Valid @ModelAttribute("variantForm")
            ProductVariantForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            addProduct(model, productId);
            return "admin/product-variant-form";
        }

        variantService.createVariant(productId, form);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Тариф успешно создан"
        );

        return redirectToList(productId);
    }

    // Форма редактирования тарифа
    @GetMapping("/{variantId}/edit")
    public String edit(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            Model model
    ) {
        addProduct(model, productId);

        model.addAttribute(
                "variantForm",
                variantService.getVariantForm(productId, variantId)
        );

        model.addAttribute("variantId", variantId);

        return "admin/product-variant-form";
    }

    // Обновление тарифа
    @PostMapping("/{variantId}")
    public String update(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            @Valid @ModelAttribute("variantForm")
            ProductVariantForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            addProduct(model, productId);
            model.addAttribute("variantId", variantId);
            return "admin/product-variant-form";
        }

        variantService.updateVariant(productId, variantId, form);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Тариф успешно обновлён"
        );

        return redirectToList(productId);
    }

    // Отключение тарифа
    @PostMapping("/{variantId}/disable")
    public String disable(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            RedirectAttributes redirectAttributes
    ) {
        variantService.disableVariant(productId, variantId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Тариф отключён"
        );

        return redirectToList(productId);
    }

    // Повторное включение тарифа
    @PostMapping("/{variantId}/enable")
    public String enable(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            RedirectAttributes redirectAttributes
    ) {
        variantService.enableVariant(productId, variantId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Тариф успешно включён"
        );

        return redirectToList(productId);
    }

    // Добавление товара в модель
    private void addProduct(Model model, Long productId) {
        model.addAttribute(
                "product",
                productRepository.findById(productId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Товар не найден"
                        ))
        );
    }

    // Возврат к списку тарифов
    private String redirectToList(Long productId) {
        return "redirect:/admin/products/"
                + productId + "/edit#tariffs";
    }
}
