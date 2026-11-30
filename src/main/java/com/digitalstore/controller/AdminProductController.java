
package com.digitalstore.controller;

import com.digitalstore.dto.AdminProductListItem;
import com.digitalstore.dto.ProductForm;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/admin/products")
public class AdminProductController {

    // Сколько изображений можно приложить за одну загрузку
    private static final int MAX_GALLERY_UPLOAD = 10;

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
    public String productList(
            @RequestParam(value = "search", required = false)
            String search,
            @RequestParam(value = "categoryId", required = false)
            Long categoryId,
            Model model
    ) {

        List<AdminProductListItem> products =
                adminProductService.getProductList(
                        search,
                        categoryId
                );

        model.addAttribute("products", products);
        model.addAttribute("totalProducts", products.size());

        model.addAttribute(
                "search",
                search == null ? "" : search.trim()
        );

        model.addAttribute("selectedCategoryId", categoryId);

        model.addAttribute(
                "isFiltered",
                categoryId != null
                        || (search != null && !search.isBlank())
        );

        addCategories(model);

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

        addCategories(model);

        return "admin/product-form";
    }

    @PostMapping
    public String createProduct(
            @Valid @ModelAttribute("productForm") ProductForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        validateSlug(form, null, bindingResult);
        validateCategory(form, bindingResult);

        if (bindingResult.hasErrors()) {

            addCategories(model);

            return "admin/product-form";
        }

        // Изображения сохраняются после проверки полей,
        // чтобы не оставлять файлы при ошибке валидации.

        List<String> imageUrls = saveProductImages(
                form,
                bindingResult
        );

        if (bindingResult.hasErrors()) {

            imageUrls.forEach(productImageService::delete);

            addCategories(model);

            return "admin/product-form";
        }

        adminProductService.createProduct(form, imageUrls);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Товар создан как черновик. "
                        + "Добавьте тарифы и опубликуйте товар."
        );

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
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        Product product = getProduct(id);

        List<ProductImage> existingImages =
                adminProductService.getProductImages(id);

        List<String> removedImageUrls = existingImages.stream()
                .filter(image -> form.getRemoveImageIds() != null
                        && form.getRemoveImageIds().contains(image.getId()))
                .map(ProductImage::getUrl)
                .toList();

        validateSlug(form, id, bindingResult);
        validateCategory(form, bindingResult);

        List<String> newImageUrls = List.of();
        String newMainImageUrl = null;

        if (!bindingResult.hasErrors()) {

            // Одиночное поле «главное изображение»:
            // заменяет текущее главное фото.

            newMainImageUrl = saveProductImage(
                    form.getImage(),
                    bindingResult
            );

            newImageUrls = saveGalleryImages(form, bindingResult);

            if (bindingResult.hasErrors()) {

                if (newMainImageUrl != null) {
                    productImageService.delete(newMainImageUrl);
                }

                newImageUrls.forEach(productImageService::delete);
            }
        }

        if (bindingResult.hasErrors()) {

            addEditorAttributes(model, product);

            return "admin/product-form";
        }

        adminProductService.updateProduct(
                id,
                form,
                newImageUrls,
                form.getRemoveImageIds(),
                newMainImageUrl
        );

        // Файлы, которые больше не используются товаром,
        // удаляются, чтобы каталог загрузок не разрастался.

        List<String> candidates = new ArrayList<>(
                removedImageUrls
        );

        if (newMainImageUrl != null && !existingImages.isEmpty()) {
            candidates.add(existingImages.get(0).getUrl());
        }

        deleteUnusedImages(id, candidates);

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

            // Ошибка публикации показывается прямо
            // в блоке «Публикация товара».

            redirectAttributes.addFlashAttribute(
                    "publishError",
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
    // ГЛАВНОЕ ИЗОБРАЖЕНИЕ И УДАЛЕНИЕ
    // ==========================================

    @PostMapping("/{id}/images/{imageId}/main")
    public String setMainImage(
            @PathVariable Long id,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {

        adminProductService.makeMainImage(id, imageId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Главное изображение обновлено"
        );

        return "redirect:/admin/products/" + id + "/edit";
    }

    @PostMapping("/{id}/images/{imageId}/delete")
    public String deleteImage(
            @PathVariable Long id,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {

        String imageUrl = adminProductService.deleteImage(
                id,
                imageId
        );

        productImageService.delete(imageUrl);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Изображение удалено из галереи"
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

        List<ProductVariant> variants =
                variantService.getVariants(product.getId());

        long activeVariantCount = variants.stream()
                .filter(variant ->
                        Boolean.TRUE.equals(variant.getActive())
                )
                .count();

        boolean hasName = product.getName() != null
                && !product.getName().isBlank();

        boolean hasImage = product.getImageUrl() != null
                && !product.getImageUrl().isBlank();

        boolean hasDescription =
                product.getDescriptionContent() != null
                        && !product.getDescriptionContent().isBlank();

        model.addAttribute("productId", product.getId());
        model.addAttribute("product", product);

        addCategories(model);

        model.addAttribute(
                "currentImageUrl",
                product.getImageUrl()
        );

        model.addAttribute(
                "currentImages",
                adminProductService.getProductImages(product.getId())
        );

        model.addAttribute("variants", variants);
        model.addAttribute("activeVariantCount", activeVariantCount);

        // Чек-лист готовности к публикации.
        // Повторяет серверные правила публикации,
        // чтобы администратор видел, чего не хватает.

        model.addAttribute("hasProductName", hasName);
        model.addAttribute("hasProductImage", hasImage);
        model.addAttribute("hasProductDescription", hasDescription);
        model.addAttribute("hasActiveVariant", activeVariantCount > 0);

        model.addAttribute(
                "readyToPublish",
                hasName
                        && hasImage
                        && hasDescription
                        && activeVariantCount > 0
        );
    }

    // ==========================================
    // СПРАВОЧНИК КАТЕГОРИЙ
    // ==========================================

    private void addCategories(Model model) {

        model.addAttribute(
                "categories",
                categoryRepository.findAllByOrderByNameAsc()
        );
    }

    // ==========================================
    // ПРОВЕРКА SLUG
    // ==========================================

    private void validateSlug(
            ProductForm form,
            Long currentId,
            BindingResult bindingResult
    ) {

        // Пустой slug уже отмечен @NotBlank

        if (form.getSlug() == null || form.getSlug().isBlank()) {
            return;
        }

        String slug = form.getSlug().trim();

        productRepository.findBySlug(slug)
                .filter(existing ->
                        currentId == null
                                || !existing.getId().equals(currentId)
                )
                .ifPresent(existing ->
                        bindingResult.rejectValue(
                                "slug",
                                "duplicate",
                                "Товар с таким slug уже существует"
                        )
                );
    }

    // ==========================================
    // ПРОВЕРКА КАТЕГОРИИ
    // ==========================================

    private void validateCategory(
            ProductForm form,
            BindingResult bindingResult
    ) {

        if (form.getCategoryId() == null) {
            return;
        }

        if (!categoryRepository.existsById(form.getCategoryId())) {
            bindingResult.rejectValue(
                    "categoryId",
                    "notFound",
                    "Выбранная категория не найдена"
            );
        }
    }

    // ==========================================
    // ЗАГРУЗКА ИЗОБРАЖЕНИЯ
    // ==========================================

    /**
     * Сохраняет изображение товара.
     *
     * <p>Ошибка загрузки (размер, формат, битый файл)
     * добавляется в BindingResult, поэтому форма
     * показывается снова с сохранёнными данными,
     * а не страница ошибки 400.</p>
     *
     * @return URL сохранённого изображения или null,
     *         если файл не выбран
     */
    private String saveProductImage(
            MultipartFile image,
            BindingResult bindingResult
    ) {

        if (image == null || image.isEmpty()) {
            return null;
        }

        try {

            return productImageService.save(image);

        } catch (ResponseStatusException exception) {

            bindingResult.rejectValue(
                    "image",
                    "invalid",
                    exception.getReason() != null
                            ? exception.getReason()
                            : "Не удалось загрузить изображение"
            );

            return null;

        } catch (IOException exception) {

            bindingResult.rejectValue(
                    "image",
                    "invalid",
                    "Не удалось сохранить изображение. "
                            + "Попробуйте ещё раз."
            );

            return null;
        }
    }

    /**
     * Сохраняет изображения нового товара: сначала
     * главное фото, затем файлы галереи. Первое
     * изображение списка становится главным.
     */
    private List<String> saveProductImages(
            ProductForm form,
            BindingResult bindingResult
    ) {

        List<String> urls = new ArrayList<>();

        String mainImage = saveProductImage(
                form.getImage(),
                bindingResult
        );

        if (bindingResult.hasErrors()) {
            return List.of();
        }

        if (mainImage != null) {
            urls.add(mainImage);
        }

        List<String> gallery = saveGalleryImages(
                form,
                bindingResult
        );

        if (bindingResult.hasErrors()) {

            urls.forEach(productImageService::delete);

            return List.of();
        }

        urls.addAll(gallery);

        return urls;
    }

    /**
     * Сохраняет несколько изображений галереи.
     *
     * <p>При ошибке уже сохранённые файлы удаляются,
     * чтобы не оставлять мусор в каталоге загрузок.</p>
     */
    private List<String> saveGalleryImages(
            ProductForm form,
            BindingResult bindingResult
    ) {

        MultipartFile[] files = form.getImages();

        if (files == null || files.length == 0) {
            return List.of();
        }

        List<String> saved = new ArrayList<>();

        for (MultipartFile file : files) {

            if (file == null || file.isEmpty()) {
                continue;
            }

            if (saved.size() >= MAX_GALLERY_UPLOAD) {
                break;
            }

            try {

                saved.add(productImageService.save(file));

            } catch (ResponseStatusException exception) {

                saved.forEach(productImageService::delete);

                bindingResult.rejectValue(
                        "images",
                        "invalid",
                        exception.getReason() != null
                                ? exception.getReason()
                                : "Не удалось загрузить изображение"
                );

                return List.of();

            } catch (IOException exception) {

                saved.forEach(productImageService::delete);

                bindingResult.rejectValue(
                        "images",
                        "invalid",
                        "Не удалось сохранить изображение. "
                                + "Попробуйте ещё раз."
                );

                return List.of();
            }
        }

        return saved;
    }

    /**
     * Удаляет файлы, на которые больше не ссылается товар.
     */
    private void deleteUnusedImages(
            Long productId,
            List<String> candidates
    ) {

        if (candidates.isEmpty()) {
            return;
        }

        Set<String> used = adminProductService
                .getProductImages(productId)
                .stream()
                .map(ProductImage::getUrl)
                .collect(Collectors.toSet());

        for (String url : candidates) {

            if (url == null || url.isBlank() || used.contains(url)) {
                continue;
            }

            productImageService.delete(url);
        }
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
