package com.digitalstore.controller;

import com.digitalstore.dto.InfoBlockForm;
import com.digitalstore.dto.InfoPageForm;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.service.InfoPageService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Рендер админских экранов информационной страницы.
 *
 * <p>Превью черновика и список блоков читают
 * {@code page.visibleBlocks} уже после возврата из сервиса.
 * При выключенном {@code open-in-view} это ленивая коллекция,
 * поэтому страница должна приходить вместе с блоками: иначе
 * администратор получал {@code 500} сразу после создания
 * страницы.</p>
 */
@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
class AdminContentPagesRenderTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private InfoPageService infoPageService;

    private MockMvc mockMvc;

    private Long pageId;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        String unique = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        InfoPageForm form = new InfoPageForm();

        form.setSection(InfoPageSection.HELP);
        form.setSlug("draft-" + unique);
        form.setTitle("Черновик " + unique);
        form.setSummary("Краткое описание черновика");
        form.setSortOrder(0);

        pageId = infoPageService.createPage(form);

        InfoBlockForm block = new InfoBlockForm();

        block.setBlockType(InfoBlockType.HTML);
        block.setHeading("Первый блок");
        block.setBody("<p>Текст черновика</p>");
        block.setSortOrder(0);
        block.setVisible(true);

        infoPageService.createBlock(pageId, block);
    }

    @AfterEach
    void tearDown() {

        if (pageId != null) {

            infoPageService.deletePage(pageId);

            pageId = null;
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rendersDraftPreviewWithBlocks() throws Exception {

        mockMvc.perform(get("/admin/content/pages/{id}/preview", pageId))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Текст черновика")
                ));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rendersBlocksList() throws Exception {

        mockMvc.perform(get("/admin/content/pages/{id}/blocks", pageId))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Первый блок")
                ));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rendersPageListWithBlockCount() throws Exception {

        mockMvc.perform(get("/admin/content/pages"))
                .andExpect(status().isOk());
    }
}
