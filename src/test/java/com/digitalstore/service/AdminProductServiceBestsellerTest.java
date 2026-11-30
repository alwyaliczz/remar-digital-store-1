package com.digitalstore.service;

import com.digitalstore.dto.ProductForm;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminProductServiceBestsellerTest {

    private final ProductRepository productRepository =
            mock(ProductRepository.class);

    private final CategoryRepository categoryRepository =
            mock(CategoryRepository.class);

    private final AdminProductService service = new AdminProductService(
            productRepository,
            categoryRepository,
            mock(ProductVariantRepository.class),
            mock(ProductImageRepository.class)
    );

    @Test
    void createsProductWithBestsellerSettings() {

        Category category = category();

        ProductForm form = form();
        form.setBestseller(true);
        form.setBestsellerOrder(3);

        when(categoryRepository.findById(1L))
                .thenReturn(Optional.of(category));

        when(productRepository.save(any(Product.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Product created = service.createProduct(form, List.of());

        assertThat(created.getBestseller()).isTrue();
        assertThat(created.getBestsellerOrder()).isEqualTo(3);
    }

    @Test
    void updatesBestsellerFlagAndOrder() {

        Product product = new Product();
        product.setBestseller(true);
        product.setBestsellerOrder(2);

        ProductForm form = form();
        form.setBestseller(false);
        form.setBestsellerOrder(7);

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        when(categoryRepository.findById(1L))
                .thenReturn(Optional.of(category()));

        service.updateProduct(
                1L,
                form,
                List.of(),
                List.of(),
                null
        );

        assertThat(product.getBestseller()).isFalse();
        assertThat(product.getBestsellerOrder()).isEqualTo(7);
    }

    @Test
    void keepsExistingOrderWhenFieldIsEmpty() {

        Product product = new Product();
        product.setBestseller(true);
        product.setBestsellerOrder(4);

        ProductForm form = form();
        form.setBestseller(false);
        form.setBestsellerOrder(null);

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        when(categoryRepository.findById(1L))
                .thenReturn(Optional.of(category()));

        service.updateProduct(
                1L,
                form,
                List.of(),
                List.of(),
                null
        );

        assertThat(product.getBestseller()).isFalse();
        assertThat(product.getBestsellerOrder()).isEqualTo(4);
    }

    @Test
    void readsBestsellerSettingsIntoEditForm() {

        Product product = new Product();
        product.setId(1L);
        product.setName("Товар");
        product.setSlug("tovar");
        product.setBestseller(true);
        product.setBestsellerOrder(5);

        Category category = category();
        product.setCategory(category);

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(product));

        ProductForm form = service.getProductForm(1L);

        assertThat(form.getBestseller()).isTrue();
        assertThat(form.getBestsellerOrder()).isEqualTo(5);
    }

    @Test
    void productServiceReturnsBestsellersFromRepository() {

        ProductRepository repository = mock(ProductRepository.class);

        ProductService productService = new ProductService(
                repository,
                mock(ProductVariantRepository.class),
                mock(ProductImageRepository.class)
        );

        Product first = new Product();
        Product second = new Product();

        when(repository.findBestsellerProducts())
                .thenReturn(List.of(first, second));

        assertThat(productService.getBestsellerProducts())
                .containsExactly(first, second);

        verify(repository).findBestsellerProducts();
    }

    private static ProductForm form() {

        ProductForm form = new ProductForm();

        form.setName("Товар");
        form.setSlug("tovar");
        form.setCategoryId(1L);
        form.setDescription("Описание");
        form.setDescriptionContent("<p>Описание</p>");

        return form;
    }

    private static Category category() {

        Category category = new Category();

        category.setId(1L);
        category.setName("Нейросети");
        category.setSlug("ai");

        return category;
    }
}
