package com.digitalstore.controller;

import com.digitalstore.dto.Breadcrumb;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.service.FaqService;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.view.RedirectView;

import java.util.ArrayList;
import java.util.List;

/**
 * Публичные разделы справки, статей и документов.
 *
 * <p>Адреса разделов закреплены за контроллером: {@code /help}
 * и {@code /articles} — списки материалов, {@code /help/{slug}},
 * {@code /articles/{slug}} и {@code /legal/{slug}} — сами
 * страницы. Содержимое приходит из админки, а метаданные
 * и разметка собираются здесь, чтобы шаблоны оставались
 * без логики.</p>
 */
@Controller
public class InfoPagesController {

    /** Slug документа «Политика обработки данных». */
    static final String PRIVACY_SLUG = "privacy";

    /** Slug документа «Пользовательское соглашение». */
    static final String TERMS_SLUG = "terms";

    private final InfoPageService infoPageService;
    private final FaqService faqService;
    private final SeoService seoService;
    private final SeoJsonLdService jsonLdService;

    public InfoPagesController(
            InfoPageService infoPageService,
            FaqService faqService,
            SeoService seoService,
            SeoJsonLdService jsonLdService
    ) {
        this.infoPageService = infoPageService;
        this.faqService = faqService;
        this.seoService = seoService;
        this.jsonLdService = jsonLdService;
    }

    // ==========================================
    // СПИСКИ МАТЕРИАЛОВ
    // ==========================================

    @GetMapping("/help")
    public String help(Model model) {

        return hub(InfoPageSection.HELP, model);
    }

    @GetMapping("/articles")
    public String articles(Model model) {

        return hub(InfoPageSection.ARTICLE, model);
    }

    // ==========================================
    // СТРАНИЦЫ МАТЕРИАЛОВ
    // ==========================================

    @GetMapping("/help/{slug}")
    public String helpPage(
            @PathVariable String slug,
            Model model
    ) {

        return render(
                infoPageService.getPublishedPage(InfoPageSection.HELP, slug),
                model
        );
    }

    @GetMapping("/articles/{slug}")
    public String articlePage(
            @PathVariable String slug,
            Model model
    ) {

        return render(
                infoPageService.getPublishedPage(
                        InfoPageSection.ARTICLE,
                        slug
                ),
                model
        );
    }

    @GetMapping("/legal/{slug}")
    public String legalPage(
            @PathVariable String slug,
            Model model
    ) {

        return render(infoPageService.getPublishedLegalPage(slug), model);
    }

    // ==========================================
    // КОРОТКИЕ АДРЕСА ДОКУМЕНТОВ
    // ==========================================

    /**
     * Документ по короткому адресу: {@code /privacy} и
     * {@code /terms} отвечают постоянной переадресацией
     * на канонический {@code /legal/…}. Такую ссылку удобно
     * указать в письме, договоре или карточке организации.
     */
    @GetMapping("/privacy")
    public RedirectView privacyAlias() {

        return legalAlias(PRIVACY_SLUG);
    }

    @GetMapping("/terms")
    public RedirectView termsAlias() {

        return legalAlias(TERMS_SLUG);
    }

    private RedirectView legalAlias(String slug) {

        InfoPage page = infoPageService.getPublishedLegalPage(slug);

        RedirectView redirect = new RedirectView(page.getPublicPath());
        redirect.setContextRelative(true);
        redirect.setStatusCode(HttpStatus.MOVED_PERMANENTLY);

        return redirect;
    }

    // ==========================================
    // ОБЩАЯ СБОРКА МОДЕЛИ
    // ==========================================

    private String hub(InfoPageSection section, Model model) {

        model.addAttribute("seo", seoService.infoHub(section));
        model.addAttribute("section", section);
        model.addAttribute(
                "pages",
                infoPageService.getPublishedPages(section)
        );

        model.addAttribute(
                "breadcrumbsJsonLd",
                jsonLdService.breadcrumbs(List.of(
                        new Breadcrumb(
                                "Главная",
                                seoService.absoluteUrl("/")
                        ),
                        new Breadcrumb(
                                section.getLabel(),
                                seoService.absoluteUrl(
                                        section.getPathPrefix()
                                )
                        )
                ))
        );

        // На странице помощи уместен короткий блок вопросов:
        // покупатель часто ищет ответ, а не инструкцию.
        if (section == InfoPageSection.HELP) {

            model.addAttribute(
                    "faqGroups",
                    faqService.getPublishedGroups()
            );
        }

        return "info-hub";
    }

    private String render(InfoPage page, Model model) {

        InfoPageSection section = page.getSection();

        String url = seoService.absoluteUrl(page.getPublicPath());

        model.addAttribute("seo", seoService.infoPage(page));
        model.addAttribute("page", page);
        model.addAttribute("section", section);

        model.addAttribute(
                "articleJsonLd",
                jsonLdService.article(page, url)
        );

        model.addAttribute(
                "breadcrumbsJsonLd",
                jsonLdService.breadcrumbs(
                        pageBreadcrumbs(page, section, url)
                )
        );

        model.addAttribute(
                "relatedPages",
                infoPageService.getRelatedPages(page, 4)
        );

        return "info-page";
    }

    /**
     * Цепочка навигации страницы. У документа она начинается
     * сразу с главной: у раздела «Документы» нет страницы-списка,
     * и ссылка на неё вела бы в никуда.
     */
    private List<Breadcrumb> pageBreadcrumbs(
            InfoPage page,
            InfoPageSection section,
            String url
    ) {

        List<Breadcrumb> breadcrumbs = new ArrayList<>();

        breadcrumbs.add(new Breadcrumb(
                "Главная",
                seoService.absoluteUrl("/")
        ));

        if (section != null && section.isHubAvailable()) {

            breadcrumbs.add(new Breadcrumb(
                    section.getLabel(),
                    seoService.absoluteUrl(section.getPathPrefix())
            ));
        }

        breadcrumbs.add(new Breadcrumb(page.getTitle(), url));

        return breadcrumbs;
    }
}
