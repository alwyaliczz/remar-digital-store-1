
package com.digitalstore.controller;

import com.digitalstore.dto.SettingsForm;
import com.digitalstore.service.SiteSettingsService;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Настройки сайта в админке.
 *
 * <p>Небольшая форма с рабочими аккаунтами компании:
 * по этим ссылкам покупатель пишет менеджеру после оплаты.</p>
 */
@Controller
@RequestMapping("/admin/settings")
public class AdminSettingsController {

    private static final String PAGE = "admin/settings";

    private final SiteSettingsService settingsService;

    public AdminSettingsController(
            SiteSettingsService settingsService
    ) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public String settings(Model model) {

        model.addAttribute(
                "settingsForm",
                settingsService.getSettingsForm()
        );

        return PAGE;
    }

    @PostMapping
    public String save(
            @Valid @ModelAttribute("settingsForm")
            SettingsForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {
            return PAGE;
        }

        try {

            settingsService.saveSettings(form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute(
                    "errorMessage",
                    exception.getMessage()
            );

            return PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Настройки сохранены"
        );

        return "redirect:/admin/settings";
    }
}
