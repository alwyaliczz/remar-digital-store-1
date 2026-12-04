
package com.digitalstore.controller;

import com.digitalstore.dto.Breadcrumb;
import com.digitalstore.entity.SiteSettings;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;
import com.digitalstore.service.SiteSettingsService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * Страница «О магазине».
 *
 * <p>Для классического поиска это страница доверия (E-E-A-T:
 * кто продаёт, как проходит оплата, как связаться), для
 * ИИ-сервисов — основной источник фактов о продавце.
 * Данные о компании здесь только те, что магазин реально
 * подтверждает: цифровые товары, оплата через PayAnyWay,
 * поддержка в Telegram и MAX.</p>
 */
@Controller
public class AboutController {

    private final SeoService seoService;
    private final SeoJsonLdService jsonLdService;
    private final SiteSettingsService siteSettingsService;
    private final InfoPageService infoPageService;
    private final MarketplaceService marketplaceService;

    public AboutController(
            SeoService seoService,
            SeoJsonLdService jsonLdService,
            SiteSettingsService siteSettingsService,
            InfoPageService infoPageService,
            MarketplaceService marketplaceService
    ) {
        this.seoService = seoService;
        this.jsonLdService = jsonLdService;
        this.siteSettingsService = siteSettingsService;
        this.infoPageService = infoPageService;
        this.marketplaceService = marketplaceService;
    }

    @GetMapping("/about")
    public String about(Model model) {

        model.addAttribute("seo", seoService.about());

        model.addAttribute(
                "organizationJsonLd",
                jsonLdService.organization()
        );

        model.addAttribute(
                "aboutPageJsonLd",
                jsonLdService.aboutPage()
        );

        // Хлебные крошки страницы: главная → о магазине.
        model.addAttribute(
                "breadcrumbsJsonLd",
                jsonLdService.breadcrumbs(List.of(
                        new Breadcrumb("Главная", seoService.absoluteUrl("/")),
                        new Breadcrumb(
                                "О магазине",
                                seoService.absoluteUrl("/about")
                        )
                ))
        );

        SiteSettings settings = siteSettingsService.getSettings();

        model.addAttribute("settings", settings);
        model.addAttribute("telegramUrl", settings.getTelegramUrl());
        model.addAttribute("maxUrl", settings.getMaxUrl());

        model.addAttribute(
                "aboutBlocks",
                infoPageService.getAboutBlocks()
        );

        model.addAttribute(
                "marketplaces",
                marketplaceService.getVisibleLinks()
        );

        return "about";
    }
}
