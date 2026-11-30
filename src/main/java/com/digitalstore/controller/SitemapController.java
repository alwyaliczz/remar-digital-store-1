
package com.digitalstore.controller;

import com.digitalstore.entity.Product;
import com.digitalstore.repository.ProductRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class SitemapController {

    private final ProductRepository productRepository;
    private final String baseUrl;

    public SitemapController(
            ProductRepository productRepository,
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.productRepository = productRepository;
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

        StringBuilder xml = new StringBuilder();

        xml.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
                """);

        // Главная страница
        appendUrl(xml, baseUrl + "/");       appendUrl(xml, baseUrl + "/faq");

        // Опубликованные товары
        for (Product product : products) {

            String productUrl = baseUrl
                    + "/product/"
                    + product.getSlug();

            appendUrl(xml, productUrl);
        }

        xml.append("</urlset>");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(xml.toString());
    }

    private void appendUrl(
            StringBuilder xml,
            String url
    ) {
        xml.append("    <url>\n");
        xml.append("        <loc>");
        xml.append(escapeXml(url));
        xml.append("</loc>\n");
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
