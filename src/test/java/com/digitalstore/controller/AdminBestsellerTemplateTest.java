package com.digitalstore.controller;

import com.digitalstore.dto.AdminProductListItem;
import com.digitalstore.entity.Category;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.service.AdminProductService;
import com.digitalstore.service.AdminProductVariantService;
import com.digitalstore.service.ProductImageService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminBestsellerTemplateTest {

    private MockMvc mockMvc;

    private CategoryRepository categoryRepository;
    private AdminProductService adminProductService;

    @BeforeEach
    void setUp() {

        categoryRepository = mock(CategoryRepository.class);
        adminProductService = mock(AdminProductService.class);

        AdminProductController controller = new AdminProductController(
                mock(ProductRepository.class),
                categoryRepository,
                adminProductService,
                mock(ProductImageService.class),
                mock(AdminProductVariantService.class)
        );

        ClassLoaderTemplateResolver resolver =
                new ClassLoaderTemplateResolver();

        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine engine = new SpringTemplateEngine();

        engine.setTemplateResolver(resolver);

        ThymeleafViewResolver viewResolver =
                new ThymeleafViewResolver();

        viewResolver.setTemplateEngine(engine);
        viewResolver.setCharacterEncoding("UTF-8");

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setViewResolvers(viewResolver)
                .build();
    }

    @Test
    void productFormContainsBestsellerFields() throws Exception {

        Category category = new Category();

        category.setId(1L);
        category.setName("Нейросети");
        category.setSlug("ai");

        when(categoryRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of(category));

        mockMvc.perform(get("/admin/products/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "name=\"bestseller\""
                )))
                .andExpect(content().string(containsString(
                        "name=\"bestsellerOrder\""
                )))
                .andExpect(content().string(containsString(
                        "Показывать товар в блоке «Хит продаж»"
                )));
    }

    @Test
    void productListShowsBestsellerBadgeAndOrder() throws Exception {

        when(adminProductService.getProductList(null, null))
                .thenReturn(List.of(new AdminProductListItem(
                        1L,
                        "Товар",
                        "tovar",
                        true,
                        null,
                        "Нейросети",
                        2,
                        2,
                        new BigDecimal("1990"),
                        true,
                        3
                )));

        when(categoryRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of());

        mockMvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("★ Хит")))
                .andExpect(content().string(containsString("№3")));
    }
}
