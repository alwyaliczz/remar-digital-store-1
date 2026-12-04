
package com.digitalstore.controller;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.service.InfoPageService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Карта сайта.
 *
 * <p>Кроме адресов отдаём {@code lastmod} (по нему поиск
 * переобходит изменённые карточки) и изображения товаров
 * в расширении sitemap-image: они попадают в поиск по картинкам
 * и помогают ИИ-сервисам связать карточку с продуктом.</p>
 */
@Controller
public class SitemapController {

    // Сколько фото товара отдавать в карту сайта
    private static final int MAX_IMAGES_PER_PRODUCT = 5;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ISO_LOCAL_DATE;

    private final ProductRepository productRepository;
    private final ProductImageRepository imageRepository;
    private final InfoPageService infoPageService;
    private final String baseUrl;

    public SitemapController(
            ProductRepository productRepository,
            ProductImageRepository imageRepository,
            InfoPageService infoPageService,
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.productRepository = productRepository;
        this.imageRepository = imageRepository;
        this.infoPageService = infoPageService;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(
            value = "/sitemap.xml",
            produces = MediaType.APPLICATION_XML_VALUE
    )
    @ResponseBody
    public ResponseEntity<String> sitemap() {

        List<Product> products =
                productRepository.findByPublishedTrue();

        Map<Long, List<ProductImage>> imagesByProduct =
                loadImages();

        StringBuilder xml = new StringBuilder();

        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset ")
                .append("xmlns=\"http://www.sitemaps.org/schemas/")
                .append("sitemap/0.9\" ")
                .append("xmlns:image=\"http://www.google.com/schemas/")
                .append("sitemap-image/1.1\">\n");

        // Постоянные страницы
        appendUrl(xml, baseUrl + "/", null, List.of(), null);
        appendUrl(xml, baseUrl + "/faq", null, List.of(), null);
        appendUrl(xml, baseUrl + "/about", null, List.of(), null);

        // Разделы справки и статей: адреса существуют всегда,
        // поэтому попадают в карту даже без опубликованных материалов.
        appendUrl(
                xml,
                baseUrl + InfoPageSection.HELP.getPathPrefix(),
                null,
                List.of(),
                null
        );
        appendUrl(
                xml,
                baseUrl + InfoPageSection.ARTICLE.getPathPrefix(),
                null,
                List.of(),
                null
        );

        appendInfoPages(xml);

        // Опубликованные товары
        for (Product product : products) {

            if (product.getSlug() == null || product.getSlug().isBlank()) {
                continue;
            }

            appendUrl(
                    xml,
                    baseUrl + "/product/" + product.getSlug(),
                    lastModified(product),
                    imageUrls(product, imagesByProduct),
                    product.getName()
            );
        }

        xml.append("</urlset>");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(xml.toString());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private Map<Long, List<ProductImage>> loadImages() {

        Map<Long, List<ProductImage>> imagesByProduct =
                new HashMap<>();

        for (ProductImage image : imageRepository
                .findAllByOrderByProductIdAscSortOrderAscIdAsc()) {

            if (image.getProduct() == null
                    || image.getProduct().getId() == null
                    || image.getUrl() == null
                    || image.getUrl().isBlank()) {
                continue;
            }

            imagesByProduct
                    .computeIfAbsent(
                            image.getProduct().getId(),
                            key -> new ArrayList<>()
                    )
                    .add(image);
        }

        return imagesByProduct;
    }

    private List<String> imageUrls(
            Product product,
            Map<Long, List<ProductImage>> imagesByProduct
    ) {

        List<String> urls = new ArrayList<>();

        List<ProductImage> images = imagesByProduct.get(product.getId());

        if (images != null) {

            for (ProductImage image : images) {

                if (urls.size() >= MAX_IMAGES_PER_PRODUCT) {
                    break;
                }

                urls.add(absolute(image.getUrl()));
            }
        }

        if (urls.isEmpty()
                && product.getImageUrl() != null
                && !product.getImageUrl().isBlank()) {

            urls.add(absolute(product.getImageUrl()));
        }

        return urls;
    }

    private String absolute(String path) {

        String value = path.trim();

        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }

        return value.startsWith("/")
                ? baseUrl + value
                : baseUrl + "/" + value;
    }

    /**
     * Опубликованные справки, статьи и документы магазина.
     * Черновики в карту сайта не попадают: поиск не должен
     * видеть недописанный текст.
     */
    private void appendInfoPages(StringBuilder xml) {

        if (infoPageService == null) {
            return;
        }

        for (InfoPageSection section : List.of(
                InfoPageSection.HELP,
                InfoPageSection.ARTICLE,
                InfoPageSection.LEGAL
        )) {

            for (InfoPage page : infoPageService.getPublishedPages(section)) {

                appendUrl(
                        xml,
                        baseUrl + page.getPublicPath(),
                        lastModified(page),
                        List.of(),
                        null
                );
            }
        }
    }

    private static String lastModified(InfoPage page) {

        LocalDateTime value = page.getLastModified();

        return value == null ? null : value.format(DATE);
    }

    private static String lastModified(Product product) {

        LocalDateTime updatedAt = product.getUpdatedAt();

        return updatedAt == null ? null : updatedAt.format(DATE);
    }

    private void appendUrl(
            StringBuilder xml,
            String url,
            String lastModified,
            List<String> images,
            String imageTitle
    ) {

        xml.append("    <url>\n");
        xml.append("        <loc>")
                .append(escapeXml(url))
                .append("</loc>\n");

        if (lastModified != null) {
            xml.append("        <lastmod>")
                    .append(lastModified)
                    .append("</lastmod>\n");
        }

        for (String image : images) {

            xml.append("        <image:image>\n");
            xml.append("            <image:loc>")
                    .append(escapeXml(image))
                    .append("</image:loc>\n");

            if (imageTitle != null && !imageTitle.isBlank()) {
                xml.append("            <image:title>")
                        .append(escapeXml(imageTitle))
                        .append("</image:title>\n");
            }

            xml.append("        </image:image>\n");
        }

        xml.append("    </url>\n");
    }

    private String escapeXml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
