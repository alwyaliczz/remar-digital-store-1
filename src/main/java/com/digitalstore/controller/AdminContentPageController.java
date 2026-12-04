package com.digitalstore.controller;

import com.digitalstore.dto.InfoBlockForm;
import com.digitalstore.dto.InfoPageForm;
import com.digitalstore.dto.PageMeta;
import com.digitalstore.entity.InfoBlock;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.service.InfoPageService;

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

import java.util.List;

/**
 * Редактор информационных страниц.
 *
 * <p>Страница и её блоки редактируются отдельно: сначала
 * администратор задаёт заголовок, раздел и описание, затем
 * собирает содержимое из блоков. Публикация — отдельное
 * действие: сервис не даст опубликовать пустую страницу.</p>
 */
@Controller
@RequestMapping("/admin/content/pages")
public class AdminContentPageController {

    private static final String LIST_PAGE = "admin/content-pages";
    private static final String FORM_PAGE = "admin/content-page-form";
    private static final String BLOCKS_PAGE = "admin/content-blocks";
    private static final String BLOCK_FORM_PAGE = "admin/content-block-form";
    private static final String STOREFRONT_PAGE = "info-page";

    private final InfoPageService infoPageService;

    public AdminContentPageController(
            InfoPageService infoPageService
    ) {
        this.infoPageService = infoPageService;
    }

    // ==========================================
    // СПИСОК И ФОРМА СТРАНИЦЫ
    // ==========================================

    @GetMapping
    public String list(Model model) {

        model.addAttribute("pages", infoPageService.getAllPages());
        model.addAttribute("sections", InfoPageSection.values());

        return LIST_PAGE;
    }

    @GetMapping("/new")
    public String newPage(Model model) {

        model.addAttribute("pageForm", new InfoPageForm());
        addReferenceData(model);

        return FORM_PAGE;
    }

    /**
     * Единая точка сохранения: форма создания и форма
     * редактирования отличаются только скрытым {@code pageId}.
     */
    @PostMapping("/save")
    public String save(
            @RequestParam(name = "pageId", required = false) Long pageId,
            @Valid @ModelAttribute("pageForm") InfoPageForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (pageId == null) {
            return createPage(
                    form,
                    bindingResult,
                    model,
                    redirectAttributes
            );
        }

        return updatePage(
                pageId,
                form,
                bindingResult,
                model,
                redirectAttributes
        );
    }

    private String createPage(
            InfoPageForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {
            addReferenceData(model);
            return FORM_PAGE;
        }

        try {

            Long id = infoPageService.createPage(form);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Страница создана. Добавьте блоки и опубликуйте её."
            );

            return "redirect:/admin/content/pages/" + id + "/blocks";

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            addReferenceData(model);

            return FORM_PAGE;
        }
    }

    @GetMapping("/{id}/edit")
    public String edit(
            @PathVariable Long id,
            Model model
    ) {

        InfoPage page = infoPageService.getPage(id);

        model.addAttribute("pageForm", infoPageService.getPageForm(id));
        model.addAttribute("page", page);
        model.addAttribute("pageId", id);

        addReferenceData(model);

        return FORM_PAGE;
    }

    private String updatePage(
            Long id,
            InfoPageForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        InfoPage page = infoPageService.getPage(id);

        if (bindingResult.hasErrors()) {

            model.addAttribute("page", page);
            model.addAttribute("pageId", id);
            addReferenceData(model);

            return FORM_PAGE;
        }

        try {

            infoPageService.updatePage(id, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            model.addAttribute("page", page);
            model.addAttribute("pageId", id);
            addReferenceData(model);

            return FORM_PAGE;
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Страница сохранена"
        );

        return "redirect:/admin/content/pages/" + id + "/edit";
    }

    // ==========================================
    // ПУБЛИКАЦИЯ И УДАЛЕНИЕ
    // ==========================================

    @PostMapping("/{id}/publish")
    public String publish(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        try {

            infoPageService.publishPage(id);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Страница опубликована"
            );

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );
        }

        return "redirect:/admin/content/pages/" + id + "/edit";
    }

    @PostMapping("/{id}/unpublish")
    public String unpublish(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        infoPageService.unpublishPage(id);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Страница снята с публикации: адрес отвечает 404"
        );

        return "redirect:/admin/content/pages/" + id + "/edit";
    }

    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes
    ) {

        try {

            infoPageService.deletePage(id);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Страница удалена"
            );

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );

            return "redirect:/admin/content/pages/" + id + "/edit";
        }

        return "redirect:/admin/content/pages";
    }

    // ==========================================
    // ПРОСМОТР ЧЕРНОВИКА
    // ==========================================

    @GetMapping("/{id}/preview")
    public String preview(
            @PathVariable Long id,
            Model model
    ) {

        InfoPage page = infoPageService.getPage(id);

        model.addAttribute("page", page);
        model.addAttribute("section", page.getSection());
        model.addAttribute("previewMode", true);
        model.addAttribute("relatedPages", List.of());

        // Черновик не должен попадать в индекс, даже если
        // администратор откроет его в браузере.
        model.addAttribute(
                "seo",
                new PageMeta(
                        page.getMetaTitle(),
                        page.getMetaDescription(),
                        null,
                        null,
                        "article",
                        PageMeta.NOINDEX_NOFOLLOW
                )
        );

        return STOREFRONT_PAGE;
    }

    // ==========================================
    // БЛОКИ
    // ==========================================

    @GetMapping("/{id}/blocks")
    public String blocks(
            @PathVariable Long id,
            Model model
    ) {

        model.addAttribute("page", infoPageService.getPage(id));
        model.addAttribute("blocks", infoPageService.getBlocks(id));

        return BLOCKS_PAGE;
    }

    @GetMapping("/{id}/blocks/new")
    public String newBlock(
            @PathVariable Long id,
            Model model
    ) {

        model.addAttribute("page", infoPageService.getPage(id));
        model.addAttribute("blockId", null);
        model.addAttribute("blockForm", new InfoBlockForm());
        model.addAttribute("blockTypes", InfoBlockType.values());

        return BLOCK_FORM_PAGE;
    }

    @PostMapping("/{id}/blocks/save")
    public String saveBlock(
            @PathVariable Long id,
            @RequestParam(name = "blockId", required = false) Long blockId,
            @Valid @ModelAttribute("blockForm") InfoBlockForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (blockId == null) {
            return createBlock(
                    id,
                    form,
                    bindingResult,
                    model,
                    redirectAttributes
            );
        }

        return updateBlock(
                id,
                blockId,
                form,
                bindingResult,
                model,
                redirectAttributes
        );
    }

    private String createBlock(
            Long id,
            InfoBlockForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {
            return blockFormPage(id, null, model);
        }

        try {

            infoPageService.createBlock(id, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            return blockFormPage(id, null, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Блок добавлен"
        );

        return "redirect:/admin/content/pages/" + id + "/blocks";
    }

    @GetMapping("/{id}/blocks/{blockId}/edit")
    public String editBlock(
            @PathVariable Long id,
            @PathVariable Long blockId,
            Model model
    ) {

        return blockFormPage(id, blockId, model);
    }

    private String updateBlock(
            Long id,
            Long blockId,
            InfoBlockForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {

        if (bindingResult.hasErrors()) {
            return blockFormPage(id, blockId, model);
        }

        try {

            infoPageService.updateBlock(id, blockId, form);

        } catch (IllegalArgumentException exception) {

            model.addAttribute("errorMessage", exception.getMessage());
            return blockFormPage(id, blockId, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Блок сохранён"
        );

        return "redirect:/admin/content/pages/" + id + "/blocks";
    }

    @PostMapping("/{id}/blocks/{blockId}/delete")
    public String deleteBlock(
            @PathVariable Long id,
            @PathVariable Long blockId,
            RedirectAttributes redirectAttributes
    ) {

        try {

            infoPageService.deleteBlock(id, blockId);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Блок удалён"
            );

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );
        }

        return "redirect:/admin/content/pages/" + id + "/blocks";
    }

    @PostMapping("/{id}/blocks/{blockId}/move")
    public String moveBlock(
            @PathVariable Long id,
            @PathVariable Long blockId,
            @RequestParam(defaultValue = "0") int delta,
            RedirectAttributes redirectAttributes
    ) {

        try {

            infoPageService.moveBlock(id, blockId, delta);

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    exception.getMessage()
            );
        }

        return "redirect:/admin/content/pages/" + id + "/blocks";
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private String blockFormPage(
            Long pageId,
            Long blockId,
            Model model
    ) {

        InfoPage page = infoPageService.getPage(pageId);

        model.addAttribute("page", page);
        model.addAttribute("blockId", blockId);
        model.addAttribute("blockTypes", InfoBlockType.values());

        if (!model.containsAttribute("blockForm")) {

            model.addAttribute(
                    "blockForm",
                    blockId == null
                            ? new InfoBlockForm()
                            : infoPageService.getBlockForm(pageId, blockId)
            );
        }

        if (blockId != null) {

            InfoBlock block = infoPageService.getBlock(pageId, blockId);

            model.addAttribute("block", block);
        }

        return BLOCK_FORM_PAGE;
    }

    private void addReferenceData(Model model) {

        model.addAttribute("sections", InfoPageSection.values());
    }
}



