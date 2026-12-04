
package com.digitalstore.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

/**
 * robots.txt.
 *
 * <p>Каталог открыт для индексации, служебные страницы закрыты.
 * Отдельные группы для ИИ-краулеров нужны не для запрета,
 * а для явного разрешения: генеративные сервисы (ChatGPT,
 * Perplexity, Claude, Яндекс Нейро) цитируют магазин только
 * тогда, когда их роботам это прямо разрешено.</p>
 */
@Controller
public class RobotsController {

    /**
     * Роботы поисковых и ответных систем, которым нужен
     * явный {@code Allow}: без своей группы они формально
     * попадают под {@code User-agent: *}, но часть сервисов
     * показывает такие сайты реже.
     */
    private static final List<String> AI_CRAWLERS = List.of(
            "GPTBot",
            "OAI-SearchBot",
            "ChatGPT-User",
            "PerplexityBot",
            "Perplexity-User",
            "ClaudeBot",
            "Claude-User",
            "Claude-SearchBot",
            "Google-Extended",
            "Applebot-Extended",
            "Amazonbot",
            "CCBot",
            "meta-externalagent",
            "YandexAdditional",
            "cohere-ai"
    );

    private final String baseUrl;

    public RobotsController(
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(
            value = "/robots.txt",
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    @ResponseBody
    public ResponseEntity<String> robots() {

        StringBuilder text = new StringBuilder();

        text.append("# robots.txt магазина REMAR\n");
        text.append("# Описание каталога для ИИ-сервисов: ")
                .append(baseUrl)
                .append("/llms.txt\n\n");

        text.append("User-agent: *\n");
        appendRules(text);

        for (String crawler : AI_CRAWLERS) {

            text.append("\n");
            text.append("User-agent: ").append(crawler).append("\n");
            appendRules(text);
        }

        text.append("\nSitemap: ").append(baseUrl).append("/sitemap.xml\n");

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(text.toString());
    }

    /**
     * Правила одинаковы для всех роботов: витрина открыта,
     * заказ, админка и API закрыты.
     */
    private void appendRules(StringBuilder text) {

        text.append("Allow: /\n");
        text.append("Disallow: /admin/\n");
        text.append("Disallow: /checkout\n");
        text.append("Disallow: /order-check\n");
        text.append("Disallow: /api/\n");
        text.append("Disallow: /login\n");
        text.append("Disallow: /logout\n");
        text.append("Disallow: /error\n");
        text.append("Disallow: /*?q=\n");
    }
}

