package com.digitalstore.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FaqController {

    private final String baseUrl;

    public FaqController(@Value("${app.site.base-url}") String baseUrl) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping("/faq")
    public String faq(Model model) {
        model.addAttribute("faqCanonicalUrl", baseUrl + "/faq");
        return "faq";
    }
}
