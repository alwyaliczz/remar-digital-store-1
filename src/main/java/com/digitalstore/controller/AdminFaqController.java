package com.digitalstore.controller;

import com.digitalstore.dto.FaqItemForm;
import com.digitalstore.entity.FaqGroup;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.service.FaqService;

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
 * Редактор вопросов и ответов.
 *
 * <p>Одна запись питает страницу {@code /faq}, разметку
 * {@code FAQPage} и {@code llms.txt}. Поэтому ответ проходит
 * очистку от опасной разметки и публикуется только после
 * проверки администратором.</p>
 */
@Controller
@RequestMapping("/admin/content/faq")
public class AdminFaqController {

    private static final String LIST_PAGE = "admin/content-faq";
    private static final String FORM_PAGE = "admin/content-faq-form";

    private final FaqService faqService;

    public AdminFaqController(FaqService faqService) {
        this.faqService = faqService;
    }

    // ==========================================
    // СПИСОК
    // ==========================================

    @GetMapping
    public String list(Model model) {

        model.addAttribute("items", faqService.getAllItems());
        model.addAttribute("publishedCount", faqService.countPublished());
        model.addAttribute("groups", FaqGroup.values());

        return LIST_PAGE;
    }

    // ==========================================
    // СОЗДАНИЕ
    // ==========================================

    @GetMapping("/new")
    public String newItem(Model model) {

        model.addAttribute("faqForm", new FaqItemForm());
        model.addAttribute("groups", FaqGroup.values());

        return FORM_PAGE;
    }

    /**
     * Единая точка сохранения: формы отличаются только
     * скрытым {@code faqId}.
     */
    @PostMapping("/save")
    public String save(
            @RequestParam(name = "faqId", required = false) Long faqId,
            @Valid @ModelAttribute("faqForm") FaqItemForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (faqId == null) {
            return createItem(
                    form,
                    bindingResult,
                    model,
                    redirectAttributes
            );
        }

        return updateItem(
                faqId,
                form,
                bindingResult,
                model,
                redirectAttributes
        );
    }

    private String createItem(
            FaqItemForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {

            model.addAttribute("groups", FaqGroup.values());

            return FORM_PAGE;
        }

        try {

            faqService.create(form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            model.addAttribute("groups", FaqGroup.values());

            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Вопрос добавлен"
        );

        return "redirect:/admin/content/faq";
    }

    // ==========================================
    // РЕДАКТИРОВАНИЕ
    // ==========================================

    @GetMapping("/{id}/edit")
    public String edit(
            @PathVariable Long id,
            Model model
    ) {

        FaqItem item = faqService.getItem(id);

        model.addAttribute("item", item);
        model.addAttribute("faqId", id);
        model.addAttribute("faqForm", faqService.getForm(id));
        model.addAttribute("groups", FaqGroup.values());

        return FORM_PAGE;
    }

    private String updateItem(
            Long id,
            FaqItemForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        FaqItem item = faqService.getItem(id);

        if (bindingResult.hasErrors()) {

            model.addAttribute("item", item);
            model.addAttribute("faqId", id);
            model.addAttribute("groups", FaqGroup.values());

            return FORM_PAGE;
        }

        try {

            faqService.update(id, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            model.addAttribute("item", item);
            model.addAttribute("faqId", id);
            model.addAttribute("groups", FaqGroup.values());

            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Вопрос сохранён"
        );

        return "redirect:/admin/content/faq";
    }

    // ==========================================
    // ПУБЛИКАЦИЯ И УДАЛЕНИЕ
    // ==========================================

    @PostMapping("/{id}/publish")
    public String publish(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        faqService.setPublished(id, true);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Вопрос опубликован"
        );

        return "redirect:/admin/content/faq";
    }

    @PostMapping("/{id}/unpublish")
    public String unpublish(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        faqService.setPublished(id, false);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Вопрос снят с публикации"
        );

        return "redirect:/admin/content/faq";
    }

    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        faqService.delete(id);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Вопрос удалён"
        );

        return "redirect:/admin/content/faq";
    }
}
