
package com.digitalstore.controller;

import com.digitalstore.dto.YandexImportSummary;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.service.YandexImportService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;

/**
 * Импорт товаров из выгрузки Яндекс.Маркета.
 */
@Controller
@RequestMapping("/admin/products/import")
public class AdminProductImportController {

    private static final int DEFAULT_LIMIT = 3;

    private final YandexImportService importService;

    private final CategoryRepository categoryRepository;

    public AdminProductImportController(
            YandexImportService importService,
            CategoryRepository categoryRepository
    ) {
        this.importService = importService;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping
    public String importPage(Model model) {

        if (!model.containsAttribute("importLimit")) {
            model.addAttribute("importLimit", DEFAULT_LIMIT);
        }

        model.addAttribute(
                "categories",
                categoryRepository.findAllByOrderByNameAsc()
        );

        return "admin/product-import";
    }

    @PostMapping
    public String importProducts(
            @RequestPart(value = "file", required = false)
            MultipartFile file,
            @RequestParam("categoryId")
            Long categoryId,
            @RequestParam(value = "limit", defaultValue = "3")
            int limit,
            @RequestParam(value = "publish", defaultValue = "false")
            boolean publish,
            @RequestParam(value = "autoCategory", defaultValue = "false")
            boolean autoCategory,
            @RequestParam(value = "groupTariffs", defaultValue = "false")
            boolean groupTariffs,
            RedirectAttributes redirectAttributes
    ) {

        try {

            YandexImportSummary summary = importService.importProducts(
                    file,
                    categoryId,
                    limit,
                    publish,
                    autoCategory,
                    groupTariffs
            );

            redirectAttributes.addFlashAttribute(
                    "importSummary",
                    summary
            );

            redirectAttributes.addFlashAttribute(
                    "importLimit",
                    limit
            );

        } catch (ResponseStatusException exception) {

            redirectAttributes.addFlashAttribute(
                    "importError",
                    exception.getReason() == null
                            ? "Не удалось выполнить импорт"
                            : exception.getReason()
            );

            redirectAttributes.addFlashAttribute(
                    "importLimit",
                    limit
            );

        } catch (IOException exception) {

            redirectAttributes.addFlashAttribute(
                    "importError",
                    "Не удалось прочитать файл. "
                            + "Проверьте, что это выгрузка .xlsx "
                            + "из кабинета Яндекс.Маркета."
            );

            redirectAttributes.addFlashAttribute(
                    "importLimit",
                    limit
            );
        }

        redirectAttributes.addFlashAttribute(
                "importAutoCategory",
                autoCategory
        );

        redirectAttributes.addFlashAttribute(
                "importGroupTariffs",
                groupTariffs
        );

        return "redirect:/admin/products/import";
    }
}
