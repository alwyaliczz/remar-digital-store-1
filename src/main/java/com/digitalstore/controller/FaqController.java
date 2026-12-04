package com.digitalstore.controller;

import com.digitalstore.entity.FaqItem;
import com.digitalstore.service.FaqService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class FaqController {

    private final SeoService seoService;
    private final SeoJsonLdService jsonLdService;
    private final FaqService faqService;

    public FaqController(
            SeoService seoService,
            SeoJsonLdService jsonLdService,
            FaqService faqService
    ) {
        this.seoService = seoService;
        this.jsonLdService = jsonLdService;
        this.faqService = faqService;
    }

    @GetMapping("/faq")
    public String faq(Model model) {

        model.addAttribute("seo", seoService.faq());

        // Вопросы и ответы берутся из одного источника:
        // страница, разметка FAQPage и llms.txt не расходятся.
        List<FaqItem> items = faqService.getPublishedItems();

        model.addAttribute("faqGroups", faqService.getPublishedGroups());
        model.addAttribute("faqJsonLd", jsonLdService.faq(items));

        return "faq";
    }
}
