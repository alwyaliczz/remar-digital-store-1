
package com.digitalstore.integration;

import com.digitalstore.entity.Category;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;

import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "crm.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderIdempotencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private OrderRepository orderRepository;

    private Long variantId;

    @BeforeEach
    void setUp() {

        String uniqueId = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        Category category = new Category();

        category.setName("Тестовая категория " + uniqueId);
        category.setSlug("test-category-" + uniqueId);

        category = categoryRepository.saveAndFlush(category);

        Product product = new Product();

        product.setName("Тестовый товар " + uniqueId);
        product.setSlug("test-product-" + uniqueId);
        product.setCategory(category);
        product.setDescription(
                "Товар для интеграционного тестирования"
        );
        product.setPublished(true);
        product.setActive(true);

        product = productRepository.saveAndFlush(product);

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName("Тестовый тариф — 1 месяц");
        variant.setPrice(new BigDecimal("990.00"));
        variant.setActive(true);

        variant = variantRepository.saveAndFlush(variant);

        this.variantId = variant.getId();
    }

    // ==========================================
    // ПОВТОРНЫЙ ЗАПРОС С ТЕМ ЖЕ КЛЮЧОМ
    // ==========================================

    @Test
    void repeatedRequestMustCreateOnlyOneOrder()
            throws Exception {

        String email = "test@example.com";
        UUID key = UUID.randomUUID();

        MockHttpSession session = new MockHttpSession();

        long before = orderRepository.count();

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_FORM_URLENCODED
                                )
                                .param("variantId", variantId.toString())
                                .param("email", email)
                                .param("idempotencyKey", key.toString())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/checkout/order"));

        Order firstOrder = orderRepository
                .findByIdempotencyKey(key)
                .orElseThrow();

        String firstOrderNumber = firstOrder.getOrderNumber();

        assertThat(session.getAttribute("checkoutOrderNumber"))
                .isEqualTo(firstOrderNumber);

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_FORM_URLENCODED
                                )
                                .param("variantId", variantId.toString())
                                .param("email", email)
                                .param("idempotencyKey", key.toString())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/checkout/order"));

        Order secondOrder = orderRepository
                .findByIdempotencyKey(key)
                .orElseThrow();

        assertThat(secondOrder.getId())
                .isEqualTo(firstOrder.getId());

        assertThat(secondOrder.getOrderNumber())
                .isEqualTo(firstOrderNumber);

        assertThat(session.getAttribute("checkoutOrderNumber"))
                .isEqualTo(firstOrderNumber);

        assertThat(orderRepository.count() - before)
                .isEqualTo(1);

        assertThat(secondOrder.getEmail())
                .isEqualTo(email);

        assertThat(secondOrder.getTotalPrice())
                .isEqualByComparingTo("990.00");
    }

    // ==========================================
    // ОДИН КЛЮЧ, НО ДРУГОЙ EMAIL
    // ==========================================

    @Test
    void differentEmailWithSameKeyMustReturnConflict()
            throws Exception {

        String key = UUID.randomUUID().toString();

        MockHttpSession session = new MockHttpSession();

        long before = orderRepository.count();

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .param("variantId", variantId.toString())
                                .param("email", "first@example.com")
                                .param("idempotencyKey", key)
                )
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .param("variantId", variantId.toString())
                                .param("email", "second@example.com")
                                .param("idempotencyKey", key)
                )
                .andExpect(status().isConflict());

        assertThat(orderRepository.count() - before)
                .isEqualTo(1);

        Order order = orderRepository
                .findByIdempotencyKey(UUID.fromString(key))
                .orElseThrow();

        assertThat(order.getEmail())
                .isEqualTo("first@example.com");
    }

    // ==========================================
    // РАЗНЫЕ КЛЮЧИ — РАЗНЫЕ ЗАКАЗЫ
    // ==========================================

    @Test
    void differentKeysMustCreateDifferentOrders()
            throws Exception {

        long before = orderRepository.count();

        UUID firstKey = UUID.randomUUID();
        UUID secondKey = UUID.randomUUID();

        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .param("variantId", variantId.toString())
                                .param("email", "test@example.com")
                                .param("idempotencyKey", firstKey.toString())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/checkout/order"));

        Order firstOrder = orderRepository
                .findByIdempotencyKey(firstKey)
                .orElseThrow();

        assertThat(session.getAttribute("checkoutOrderNumber"))
                .isEqualTo(firstOrder.getOrderNumber());

        mockMvc.perform(
                        post("/checkout")
                                .session(session)
                                .with(csrf())
                                .param("variantId", variantId.toString())
                                .param("email", "test@example.com")
                                .param("idempotencyKey", secondKey.toString())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/checkout/order"));

        Order secondOrder = orderRepository
                .findByIdempotencyKey(secondKey)
                .orElseThrow();

        assertThat(firstOrder.getId())
                .isNotEqualTo(secondOrder.getId());

        assertThat(firstOrder.getOrderNumber())
                .isNotEqualTo(secondOrder.getOrderNumber());

        assertThat(session.getAttribute("checkoutOrderNumber"))
                .isEqualTo(secondOrder.getOrderNumber());

        assertThat(orderRepository.count() - before)
                .isEqualTo(2);
    }
}
