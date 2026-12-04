package com.digitalstore.controller;

import com.digitalstore.dto.MarketplaceLinkForm;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.service.MarketplaceService;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Ссылки на маркетплейсы в админке.
 *
 * <p>Видимые ссылки показываются на странице «О магазине»
 * и попадают в разметку {@code OnlineStore.sameAs}. Скрытая
 * ссылка остаётся в админке, но не подтверждает аккаунт
 * перед поисковыми системами.</p>
 */
@Controller
@RequestMapping("/admin/content/marketplaces")
public class AdminMarketplaceController {

    private static final String LIST_PAGE = "admin/content-marketplaces";
    private static final String FORM_PAGE = "admin/content-marketplace-form";

    private final MarketplaceService marketplaceService;

    public AdminMarketplaceController(
            MarketplaceService marketplaceService
    ) {
        this.marketplaceService = marketplaceService;
    }

    @GetMapping
    public String list(Model model) {

        model.addAttribute("links", marketplaceService.getAllLinks());
        model.addAttribute("visibleCount", marketplaceService.countVisible());

        return LIST_PAGE;
    }

    @GetMapping("/new")
    public String newLink(Model model) {

        model.addAttribute("marketplaceForm", new MarketplaceLinkForm());

        return FORM_PAGE;
    }

    /**
     * Единая точка сохранения: формы отличаются только
     * скрытым {@code linkId}.
     */
    @PostMapping("/save")
    public String save(
            @RequestParam(name = "linkId", required = false) Long linkId,
            @Valid @ModelAttribute("marketplaceForm")
            MarketplaceLinkForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (linkId == null) {
            return createLink(
                    form,
                    bindingResult,
                    model,
                    redirectAttributes
            );
        }

        return updateLink(
                linkId,
                form,
                bindingResult,
                model,
                redirectAttributes
        );
    }

    private String createLink(
            MarketplaceLinkForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {
            return FORM_PAGE;
        }

        try {

            marketplaceService.create(form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());

            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Площадка добавлена"
        );

        return "redirect:/admin/content/marketplaces";
    }

    @GetMapping("/{id}/edit")
    public String edit(
            @PathVariable Long id,
            Model model
    ) {

        MarketplaceLink link = marketplaceService.getLink(id);

        model.addAttribute("link", link);
        model.addAttribute("linkId", id);
        model.addAttribute(
                "marketplaceForm",
                marketplaceService.getForm(id)
        );

        return FORM_PAGE;
    }

    private String updateLink(
            Long id,
            MarketplaceLinkForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        MarketplaceLink link = marketplaceService.getLink(id);

        if (bindingResult.hasErrors()) {

            model.addAttribute("link", link);
            model.addAttribute("linkId", id);

            return FORM_PAGE;
        }

        try {

            marketplaceService.update(id, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            model.addAttribute("link", link);
            model.addAttribute("linkId", id);

            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Площадка сохранена"
        );

        return "redirect:/admin/content/marketplaces";
    }

    @PostMapping("/{id}/publish")
    public String show(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        marketplaceService.setVisible(id, true);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Площадка показывается покупателям"
        );

        return "redirect:/admin/content/marketplaces";
    }

    @PostMapping("/{id}/unpublish")
    public String hide(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        marketplaceService.setVisible(id, false);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Площадка скрыта с витрины"
        );

        return "redirect:/admin/content/marketplaces";
    }

    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        marketplaceService.delete(id);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Площадка удалена"
        );

        return "redirect:/admin/content/marketplaces";
    }
}
